package com.dineaura.realtime;

import com.dineaura.config.AppProperties;
import com.dineaura.exception.ApiException;
import com.dineaura.model.GuestSession;
import com.dineaura.model.User;
import com.dineaura.repository.GuestSessionRepository;
import com.dineaura.repository.UserRepository;
import com.dineaura.security.GuestPrincipal;
import com.dineaura.service.GuestTokenService;
import com.dineaura.service.JwtService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.socket.engineio.server.EngineIoServer;
import io.socket.engineio.server.EngineIoServerOptions;
import io.socket.engineio.server.EngineIoSocket;
import io.socket.socketio.server.SocketIoNamespace;
import io.socket.socketio.server.SocketIoServer;
import io.socket.socketio.server.SocketIoSocket;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Server Socket.IO (socket.io-server-java, tuong thich socket.io-client v4) chay trong Tomcat,
 * chung port voi API tai /socket.io/ - giong backend Express cu nen frontend chi can 1 URL.
 * Long-polling di qua EngineIoServlet, websocket qua EngineIoWebSocketEndpoint (SocketConfig).
 *
 * Client ket noi kem auth: { token } - access token nhan vien hoac guestToken cua khach.
 * Token duoc kiem tra ngay khi goi CONNECT toi (truoc khi thu vien tra CONNECT): token sai thi
 * server gui CONNECT_ERROR (client nhan "connect_error", khong bao gio "connect") roi dong ket noi.
 * Sau khi xac thuc, client tu dong vao cac phong theo role (xem SocketRooms).
 * Token het han thi server tu ngat ket noi.
 */
@Slf4j
@Component
public class SocketServer {
    private static final String NAMESPACE = "/";

    private final SocketProperties props;
    private final List<Pattern> allowedOrigins;
    private final JwtService jwtService;
    private final GuestTokenService guestTokenService;
    private final UserRepository userRepository;
    private final GuestSessionRepository sessionRepository;
    private final ObjectMapper objectMapper;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "socket-expiry");
        t.setDaemon(true);
        return t;
    });

    /** Socket da xac thuc: socketId -> nguoi dung + hen gio ngat khi token het han. */
    private final Map<String, Connection> connections = new ConcurrentHashMap<>();
    /** Ket qua xac thuc goi CONNECT, theo id ket noi engine.io, cho toi khi socket "connection". */
    private final Map<String, SocketPrincipal> authenticated = new ConcurrentHashMap<>();

    private EngineIoServer engine;
    private SocketIoNamespace namespace;

    private record Connection(SocketPrincipal principal, ScheduledFuture<?> expiry) {
    }

    public SocketServer(SocketProperties props, AppProperties appProps, JwtService jwtService,
                        GuestTokenService guestTokenService, UserRepository userRepository,
                        GuestSessionRepository sessionRepository, ObjectMapper objectMapper) {
        this.props = props;
        this.allowedOrigins = appProps.cors().allowedOrigins().stream().map(SocketServer::wildcard).toList();
        this.jwtService = jwtService;
        this.guestTokenService = guestTokenService;
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.objectMapper = objectMapper;
    }

    // ---------------------------------------------------------------- lifecycle

    @PostConstruct
    void start() {
        if (!props.isEnabled()) {
            log.info("Socket.IO disabled (app.socket.enabled=false)");
            return;
        }
        // CORS cua long-polling do Spring (SecurityConfig.corsSource) xu ly, tranh tra header 2 lan.
        EngineIoServerOptions options = EngineIoServerOptions.newFromDefault().setCorsHandlingDisabled(true);
        engine = new EngineIoServer(options);
        // Dang ky TRUOC SocketIoServer: listener "data" cua minh chay truoc khi thu vien xu ly goi CONNECT.
        engine.on("connection", args -> guard((EngineIoSocket) args[0]));
        namespace = new SocketIoServer(engine).namespace(NAMESPACE);
        namespace.on("connection", args -> onConnection((SocketIoSocket) args[0]));
        log.info("Socket.IO listening on the API port at /socket.io/");
    }

    @PreDestroy
    void stop() {
        if (engine != null) {
            engine.shutdown();
        }
        scheduler.shutdownNow();
    }

    /** null khi socket bi tat (app.socket.enabled=false). */
    EngineIoServer engine() {
        return engine;
    }

    /** Kiem tra Origin cua yeu cau nang cap websocket (long-polling da co CORS cua Spring). */
    boolean originAllowed(String origin) {
        return origin == null || origin.isBlank()
                || allowedOrigins.stream().anyMatch(p -> p.matcher(origin).matches());
    }

    // ---------------------------------------------------------------- emit

    /** Gui su kien toi tat ca client trong cac phong; client o nhieu phong chi nhan 1 lan. */
    void emitToRooms(String event, Object payload, Set<String> rooms) {
        if (namespace == null || rooms.isEmpty()) {
            return;
        }
        Object[] args = payload == null ? new Object[0] : new Object[]{toJson(payload)};
        namespace.broadcast(rooms.toArray(String[]::new), event, args);
    }

    /** Doi payload sang org.json qua Jackson de JSON giong het response REST (_id, ngay ISO, null...). */
    private Object toJson(Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            if (json.startsWith("{")) return new JSONObject(json);
            if (json.startsWith("[")) return new JSONArray(json);
            return JSONObject.stringToValue(json);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Cannot serialize socket payload", e);
        }
    }

    // ---------------------------------------------------------------- connect + auth

    /** Chan goi CONNECT (socket.io "0{auth}") de xac thuc truoc khi thu vien tra CONNECT cho client. */
    private void guard(EngineIoSocket connection) {
        connection.on("data", args -> {
            if (args.length > 0 && args[0] instanceof String packet && packet.startsWith("0")) {
                onConnectPacket(connection, packet);
            }
        });
        connection.on("close", args -> authenticated.remove(connection.getId()));
    }

    private void onConnectPacket(EngineIoSocket connection, String packet) {
        String rest = packet.substring(1);
        String nsp = NAMESPACE;
        if (rest.startsWith("/")) {
            int comma = rest.indexOf(',');
            nsp = comma < 0 ? rest : rest.substring(0, comma);
            rest = comma < 0 ? "" : rest.substring(comma + 1);
        }
        if (!NAMESPACE.equals(nsp)) {
            return; // namespace khac: thu vien tu tra loi "Invalid namespace"
        }
        try {
            String token = rest.startsWith("{") ? readToken(new JSONObject(rest)) : null;
            if (token == null) {
                throw ApiException.unauthorized("UNAUTHORIZED", "Unauthorized");
            }
            authenticated.put(connection.getId(), isGuestToken(token) ? guest(token) : staff(token));
        } catch (ApiException e) {
            reject(connection, e.getMessage());
        } catch (RuntimeException e) {
            log.warn("Socket auth error", e);
            reject(connection, "Unauthorized");
        }
    }

    /**
     * Giong middleware next(new Error(...)) cua socket.io Node: gui CONNECT_ERROR roi dong ket noi.
     * Ket noi dong (khong con OPEN) nen thu vien khong gui CONNECT cho client nua.
     */
    private static void reject(EngineIoSocket connection, String message) {
        String error = new JSONObject().put("message", message).toString();
        connection.send(new io.socket.engineio.server.parser.Packet<>(
                io.socket.engineio.server.parser.Packet.MESSAGE, "4" + error));
        connection.close();
    }

    private void onConnection(SocketIoSocket socket) {
        SocketPrincipal principal = authenticated.remove(socket.getClient().getConnection().getId());
        if (principal == null) {
            socket.disconnect(true); // khong qua buoc xac thuc (khong the xay ra voi namespace "/")
            return;
        }

        joinRooms(socket, principal);
        ScheduledFuture<?> expiry = null;
        if (principal.expiresAt() != null) {
            long delay = Math.max(0, Duration.between(Instant.now(), principal.expiresAt()).toMillis());
            expiry = scheduler.schedule(() -> socket.disconnect(true), delay, TimeUnit.MILLISECONDS);
        }
        connections.put(socket.getId(), new Connection(principal, expiry));
        socket.on("disconnect", args -> onDisconnect(socket));
        registerClientEvents(socket);
        log.debug("Socket {} connected as {}", principal.userId(), principal.isCustomer() ? "CUSTOMER" : principal.role());
    }

    private static String readToken(JSONObject auth) {
        String token = auth.optString("token", "").trim();
        return token.isEmpty() ? null : token;
    }

    private void onDisconnect(SocketIoSocket socket) {
        Connection c = connections.remove(socket.getId());
        if (c != null && c.expiry() != null) {
            c.expiry().cancel(false);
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

    private static void joinRooms(SocketIoSocket socket, SocketPrincipal p) {
        socket.joinRoom(SocketRooms.user(p.userId()));
        if (p.isCustomer()) {
            socket.joinRoom(SocketRooms.session(p.sessionId()));
        } else {
            if (p.restaurantId() != null) socket.joinRoom(SocketRooms.restaurantRole(p.role(), p.restaurantId()));
            if (p.branchId() != null) socket.joinRoom(SocketRooms.branchRole(p.role(), p.branchId()));
        }
    }

    // ---------------------------------------------------------------- client events

    /** Khach them / sua mon trong gio -> bao cho cac khach khac cung ban (giu cho frontend cu). */
    private void registerClientEvents(SocketIoSocket socket) {
        socket.on(SocketEvents.ORDER_ITEM_CREATE, args -> relayToSession(socket, SocketEvents.ORDER_ITEM_CREATED,
                args, "tableId", "orderItemId", "quantity", "createdBy"));
        socket.on(SocketEvents.ORDER_ITEM_UPDATE, args -> relayToSession(socket, SocketEvents.ORDER_ITEM_UPDATED,
                args, "tableId", "orderItemId", "quantity", "updatedBy"));
    }

    private void relayToSession(SocketIoSocket socket, String event, Object[] args, String... fields) {
        Connection c = connections.get(socket.getId());
        if (c == null || !c.principal().isCustomer() || args.length == 0 || !(args[0] instanceof JSONObject data)) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        for (String f : fields) {
            payload.put(f, data.isNull(f) ? null : data.get(f));
        }
        emitToRooms(event, payload, Set.of(SocketRooms.session(c.principal().sessionId())));
    }

    /**
     * Origin cho phep dang pattern giong CORS cua Spring. Dau "*" o cuoi ("http://localhost:*") chi khop so cong
     * (chu so), cac "*" khac (vd https://*.dineaura.vn) khop bat ky chuoi nao.
     */
    private static Pattern wildcard(String origin) {
        String o = origin.trim();
        if (o.endsWith(":*")) {
            String hostPart = Pattern.quote(o.substring(0, o.length() - 1)).replace("*", "\\E.*\\Q");
            return Pattern.compile(hostPart + "\\d+");
        }
        return Pattern.compile(Pattern.quote(o).replace("*", "\\E.*\\Q"));
    }
}
