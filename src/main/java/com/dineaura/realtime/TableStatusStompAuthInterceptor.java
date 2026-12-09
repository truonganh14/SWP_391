package com.dineaura.realtime;

import com.dineaura.common.ApiException;
import com.dineaura.security.AuthUser;
import com.dineaura.security.JwtService;
import com.dineaura.table.TableStatusAccess;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enforces JWT authentication, live MongoDB user validation, token expiration checks,
 * strict destination matching, and multi-tenant branch isolation on STOMP frames.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TableStatusStompAuthInterceptor implements ChannelInterceptor {
    static final String ATTR_TOKEN_EXPIRES_AT = TableStatusStompAuthInterceptor.class.getName() + ".tokenExpiresAt";
    private static final Pattern BRANCH_TOPIC = Pattern.compile("^/topic/branches/([a-fA-F0-9]{24})/table-status$");

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final TableStatusAccess tableStatusAccess;
    private final TableStatusSubscriptionRegistry subscriptionRegistry;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();
        return switch (command) {
            case CONNECT -> handleConnect(message, accessor);
            case SUBSCRIBE -> handleSubscribe(message, accessor);
            case UNSUBSCRIBE -> {
                subscriptionRegistry.unregister(accessor.getSessionId(), accessor.getSubscriptionId());
                yield message;
            }
            case DISCONNECT -> {
                subscriptionRegistry.removeSession(accessor.getSessionId());
                yield message;
            }
            case SEND -> throw new MessageDeliveryException(message,
                    "FORBIDDEN: Clients are not permitted to publish table status events.");
            default -> message;
        };
    }

    private Message<?> handleConnect(Message<?> message, StompHeaderAccessor accessor) {
        String rawHeader = firstHeader(accessor, "Authorization", "authorization");
        if (rawHeader == null || !rawHeader.startsWith("Bearer ")) {
            throw new MessageDeliveryException(message, "UNAUTHORIZED: Missing Bearer access token.");
        }
        String token = rawHeader.substring(7).trim();
        Claims claims;
        try {
            claims = jwtService.parse(token, JwtService.TYPE_ACCESS);
        } catch (ApiException ex) {
            throw new MessageDeliveryException(message, "UNAUTHORIZED:" + ex.getErrorCode() + ": " + ex.getMessage());
        }
        User user = loadActiveUser(message, claims.getSubject());
        AuthUser principal = AuthUser.of(user);
        var auth = new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        accessor.setUser(auth);

        Map<String, Object> sessionAttrs = accessor.getSessionAttributes();
        if (sessionAttrs != null) {
            Date expiration = claims.getExpiration();
            if (expiration != null) {
                sessionAttrs.put(ATTR_TOKEN_EXPIRES_AT, expiration.toInstant());
            }
        }
        return message;
    }

    private Message<?> handleSubscribe(Message<?> message, StompHeaderAccessor accessor) {
        AuthUser sessionUser = extractAuthUser(accessor.getUser());
        if (sessionUser == null) {
            throw new MessageDeliveryException(message, "UNAUTHORIZED: Unauthenticated STOMP session.");
        }
        Map<String, Object> sessionAttrs = accessor.getSessionAttributes();
        if (sessionAttrs != null && sessionAttrs.get(ATTR_TOKEN_EXPIRES_AT) instanceof Instant expiresAt
                && !Instant.now().isBefore(expiresAt)) {
            subscriptionRegistry.removeSession(accessor.getSessionId());
            throw new MessageDeliveryException(message, "UNAUTHORIZED:TOKEN_EXPIRED: Access token expired.");
        }

        String destination = accessor.getDestination();
        if (destination == null) {
            throw new MessageDeliveryException(message, "FORBIDDEN: Subscription destination is required.");
        }
        Matcher matcher = BRANCH_TOPIC.matcher(destination);
        if (!matcher.matches()) {
            throw new MessageDeliveryException(message, "FORBIDDEN: Unsupported subscription destination.");
        }
        String branchId = matcher.group(1).toLowerCase();

        // Reload fresh user from MongoDB so revocation/role/branch changes take effect immediately.
        User freshUser = loadActiveUser(message, sessionUser.id());
        AuthUser current = AuthUser.of(freshUser);
        try {
            tableStatusAccess.requireAccessibleBranchForUser(current, branchId);
        } catch (ApiException ex) {
            throw new MessageDeliveryException(message,
                    ex.getStatus().value() + ":" + ex.getErrorCode() + ": " + ex.getMessage());
        }

        String sessionId = accessor.getSessionId();
        String subscriptionId = accessor.getSubscriptionId();
        if (sessionId != null && subscriptionId != null) {
            boolean registered = subscriptionRegistry.register(sessionId, subscriptionId, branchId);
            if (!registered) {
                throw new MessageDeliveryException(message,
                        "CONFLICT:DUPLICATE_SUBSCRIPTION: Session is already subscribed to this branch.");
            }
        }
        return message;
    }

    private User loadActiveUser(Message<?> message, String userId) {
        if (userId == null || userId.isBlank()) {
            throw new MessageDeliveryException(message, "UNAUTHORIZED:USER_NOT_FOUND: Invalid token subject.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new MessageDeliveryException(message, "UNAUTHORIZED:USER_NOT_FOUND: Account not found."));
        if (!user.accountActive()) {
            throw new MessageDeliveryException(message, "FORBIDDEN:ACCOUNT_BANNED: Account is not active.");
        }
        if (user.getRole() == null) {
            throw new MessageDeliveryException(message, "FORBIDDEN: Account has no assigned role.");
        }
        return user;
    }

    private static AuthUser extractAuthUser(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken token
                && token.getPrincipal() instanceof AuthUser authUser) {
            return authUser;
        }
        return null;
    }

    private static String firstHeader(StompHeaderAccessor accessor, String... names) {
        for (String name : names) {
            String value = accessor.getFirstNativeHeader(name);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
