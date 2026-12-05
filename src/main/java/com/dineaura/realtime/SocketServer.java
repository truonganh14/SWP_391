package com.dineaura.realtime;

import com.corundumstudio.socketio.AuthTokenResult;
import com.corundumstudio.socketio.AuthorizationResult;
import com.corundumstudio.socketio.Configuration;
import com.corundumstudio.socketio.HandshakeData;
import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.dineaura.common.ApiException;
import com.dineaura.config.AppProperties;
import com.dineaura.customer.GuestPrincipal;
import com.dineaura.customer.GuestSession;
import com.dineaura.customer.GuestSessionRepository;
import com.dineaura.customer.GuestTokenService;
import com.dineaura.security.JwtService;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Server Socket.IO (netty-socketio, tuong thich socket.io-client v4).
 * Client ket noi kem auth: { token } - access token nhan vien hoac guestToken cua khach.
 * Sau khi xac thuc, client tu dong vao cac phong theo role (xem SocketRooms).
 * Token het han thi server tu ngat ket noi.
 */
@Slf4j
@Component
public class SocketServer implements SmartLifecycle {
    private static final String EXPIRY_TASK_KEY = "expiryTask";

    private final SocketProperties props;
    private final List<Pattern> allowedOrigins;
    private final JwtService jwtService;
    private final GuestTokenService guestTokenService;
    private final UserRepository userRepository;
    private final GuestSessionRepository sessionRepository;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "socket-expiry");
        t.setDaemon(true);
        return t;
    });

    private SocketIOServer server;
    private volatile boolean running;

    public SocketServer(SocketProperties props, AppProperties appProps, JwtService jwtService,
                        GuestTokenService guestTokenService, UserRepository userRepository,
                        GuestSessionRepository sessionRepository) {
        this.props = props;
        this.allowedOrigins = appProps.cors().allowedOrigins().stream().map(SocketServer::wildcard).toList();
        this.jwtService = jwtService;
        this.guestTokenService = guestTokenService;
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void start() {
        if (!props.isEnabled()) {
            log.info("Socket.IO disabled (app.socket.enabled=false)");
            return;
        }
        Configuration cfg = new Configuration();
        cfg.setHostname(props.hostOrDefault());
        cfg.setPort(props.portOrDefault());
        // origin = null: tra lai dung Origin cua request (sau khi da kiem tra o checkOrigin).
        cfg.setAuthorizationListener(this::checkOrigin);
        server = new SocketIOServer(cfg);
        server.getNamespace("").addAuthTokenListener(this::authenticate);
        server.addConnectListener(this::onConnect);
        server.addDisconnectListener(this::onDisconnect);
        registerClientEvents();
        server.start();
        running = true;
        log.info("Socket.IO listening on {}:{}", props.hostOrDefault(), props.portOrDefault());
    }

    @Override
    public void stop() {
        if (server != null) {
            server.stop();
        }
        scheduler.shutdownNow();
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    // ---------------------------------------------------------------- emit

    /** Gui su kien toi tat ca client trong cac phong; client o nhieu phong chi nhan 1 lan. */
    void emitToRooms(String event, Object payload, Set<String> rooms) {
        if (server == null) {
            return;
        }
        Set<SocketIOClient> clients = rooms.stream()
                .flatMap(r -> server.getRoomOperations(r).getClients().stream())
                .collect(Collectors.toSet());
        Object[] args = payload == null ? new Object[0] : new Object[]{payload};
        clients.forEach(c -> c.sendEvent(event, args));
    }

    // ---------------------------------------------------------------- auth

    private AuthorizationResult checkOrigin(HandshakeData data) {
        String origin = data.getHttpHeaders().get("Origin");
        if (origin == null || allowedOrigins.stream().anyMatch(p -> p.matcher(origin).matches())) {
            return AuthorizationResult.SUCCESSFUL_AUTHORIZATION;
        }
        log.debug("Socket rejected origin {}", origin);
        return AuthorizationResult.FAILED_AUTHORIZATION;
    }

    private AuthTokenResult authenticate(Object auth, SocketIOClient client) {
        String token = auth instanceof Map<?, ?> m && m.get("token") instanceof String s ? s.trim() : null;
        if (token == null || token.isEmpty()) {
            return fail("Unauthorized");
        }
        try {
            SocketPrincipal principal = isGuestToken(token) ? guest(token) : staff(token);
            client.set(SocketPrincipal.CLIENT_KEY, principal);
            joinRooms(client, principal);
            return AuthTokenResult.AuthTokenResultSuccess;
        } catch (ApiException e) {
            return fail(e.getMessage());
        } catch (RuntimeException e) {
            log.warn("Socket auth error", e);
            return fail("Unauthorized");
        }
    }

    private boolean isGuestToken(String token) {
        try {
            guestTokenService.parse(token);
            return true;
        } catch (ApiException e) {
            return false;
        }
    }

    private SocketPrincipal guest(String token) {
        GuestPrincipal g = guestTokenService.parse(token);
        GuestSession session = sessionRepository.findById(g.sessionId())
                .filter(GuestSession::open)
                .orElseThrow(() -> ApiException.unauthorized("TOKEN_EXPIRED", "Session not found or has ended"));
        return new SocketPrincipal(g.guestId(), null, session.getRestaurantId(), session.getBranchId(),
                session.getId(), guestTokenService.expiresAt(token));
    }

    private SocketPrincipal staff(String token) {
        Claims claims = jwtService.parse(token, JwtService.TYPE_ACCESS);
        User user = userRepository.findById(claims.getSubject())
                .orElseThrow(() -> ApiException.unauthorized("USER_NOT_FOUND", "User not found"));
        if (!user.accountActive()) {
            throw ApiException.forbidden("Account disabled");
        }
        return new SocketPrincipal(user.getId(), user.getRole(), user.getRestaurantId(), user.getBranchId(),
                null, claims.getExpiration().toInstant());
    }

    private static AuthTokenResult fail(String message) {
        return new AuthTokenResult(false, Map.of("message", message));
    }

    // ---------------------------------------------------------------- connect

    /**
     * Luu y: netty-socketio goi connect listener ngay luc bat tay engine.io, TRUOC khi client gui
     * auth token (goi CONNECT). Vi vay khong ngat ket noi o day; vao phong ngay khi xac thuc xong.
     */
    private void onConnect(SocketIOClient client) {
        // Client chua xac thuc thi khong o phong nao nen khong nhan duoc su kien.
    }

    private void joinRooms(SocketIOClient client, SocketPrincipal p) {
        client.joinRoom(SocketRooms.user(p.userId()));
        if (p.isCustomer()) {
            client.joinRoom(SocketRooms.session(p.sessionId()));
        } else {
            if (p.restaurantId() != null) client.joinRoom(SocketRooms.restaurantRole(p.role(), p.restaurantId()));
            if (p.branchId() != null) client.joinRoom(SocketRooms.branchRole(p.role(), p.branchId()));
        }
        if (p.expiresAt() != null) {
            long delay = Math.max(0, Duration.between(Instant.now(), p.expiresAt()).toMillis());
            client.set(EXPIRY_TASK_KEY, scheduler.schedule(client::disconnect, delay, TimeUnit.MILLISECONDS));
        }
        log.debug("Socket {} connected as {}", p.userId(), p.isCustomer() ? "CUSTOMER" : p.role());
    }

    private void onDisconnect(SocketIOClient client) {
        ScheduledFuture<?> task = client.get(EXPIRY_TASK_KEY);
        if (task != null) {
            task.cancel(false);
        }
    }

    /** Khach them / sua mon trong gio -> bao cho cac khach khac cung ban (dong bo gio hang). */
    @SuppressWarnings("rawtypes")
    private void registerClientEvents() {
        server.addEventListener(SocketEvents.ORDER_ITEM_CREATE, Map.class, (client, data, ack) ->
                relayToSession(client, SocketEvents.ORDER_ITEM_CREATED, data,
                        "tableId", "orderItemId", "quantity", "createdBy"));
        server.addEventListener(SocketEvents.ORDER_ITEM_UPDATE, Map.class, (client, data, ack) ->
                relayToSession(client, SocketEvents.ORDER_ITEM_UPDATED, data,
                        "tableId", "orderItemId", "quantity", "updatedBy"));
    }

    private void relayToSession(SocketIOClient client, String event, Map<?, ?> data, String... fields) {
        SocketPrincipal p = client.get(SocketPrincipal.CLIENT_KEY);
        if (p == null || !p.isCustomer() || data == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        for (String f : fields) {
            payload.put(f, data.get(f));
        }
        emitToRooms(event, payload, Set.of(SocketRooms.session(p.sessionId())));
    }

    private static Pattern wildcard(String origin) {
        return Pattern.compile(Pattern.quote(origin.trim()).replace("*", "\\E.*\\Q"));
    }

}
