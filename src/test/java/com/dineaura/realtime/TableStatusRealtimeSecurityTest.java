package com.dineaura.realtime;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.config.AppProperties;
import com.dineaura.security.AuthUser;
import com.dineaura.security.JwtService;
import com.dineaura.table.TableStatus;
import com.dineaura.table.TableStatusAccess;
import com.dineaura.table.TableStatusEvent;
import com.dineaura.table.TableStatusEventType;
import com.dineaura.table.TableStatusTrigger;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TableStatusRealtimeSecurityTest {
    private static final String RESTAURANT_ID = "6748762d9758a962e4dfbd80";
    private static final String BRANCH_ID = "6748762d9758a962e4dfbd81";
    private static final String OTHER_BRANCH_ID = "6748762d9758a962e4dfbd99";
    private static final String USER_ID = "6748762d9758a962e4dfbd82";

    private final JwtService jwt = new JwtService(new AppProperties(
            new AppProperties.Jwt("dineaura-realtime-security-unit-test-secret-key", Duration.ofHours(1), Duration.ofDays(1)),
            new AppProperties.Cors(List.of("http://localhost:3001"))
    ));
    private final UserRepository users = mock(UserRepository.class);
    private final TableStatusAccess access = mock(TableStatusAccess.class);
    private final TableStatusSubscriptionRegistry registry = new TableStatusSubscriptionRegistry();
    private final TableStatusStompAuthInterceptor interceptor =
            new TableStatusStompAuthInterceptor(jwt, users, access, registry);
    private final MessageChannel channel = mock(MessageChannel.class);

    @Test
    void authenticatesValidConnectAndRejectsMissingInvalidAndExpiredTokens() {
        User owner = activeUser(Role.OWNER);
        when(users.findById(USER_ID)).thenReturn(Optional.of(owner));
        String validToken = jwt.accessToken(owner);

        // Valid CONNECT
        Message<?> connected = interceptor.preSend(connectFrame("Bearer " + validToken), channel);
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(connected);
        assertThat(accessor.getUser()).isInstanceOf(UsernamePasswordAuthenticationToken.class);
        assertThat(((UsernamePasswordAuthenticationToken) accessor.getUser()).getPrincipal())
                .isEqualTo(AuthUser.of(owner));

        // Missing token
        assertThatThrownBy(() -> interceptor.preSend(connectFrame(null), channel))
                .isInstanceOf(MessageDeliveryException.class)
                .hasMessageContaining("UNAUTHORIZED");

        // Invalid token
        assertThatThrownBy(() -> interceptor.preSend(connectFrame("Bearer not-a-jwt"), channel))
                .isInstanceOf(MessageDeliveryException.class)
                .hasMessageContaining("INVALID_TOKEN");

        // Expired token
        JwtService expiredJwt = new JwtService(new AppProperties(
                new AppProperties.Jwt("dineaura-realtime-security-unit-test-secret-key", Duration.ofSeconds(-5), Duration.ofDays(1)),
                new AppProperties.Cors(List.of("http://localhost:3001"))
        ));
        String expiredToken = expiredJwt.accessToken(owner);
        assertThatThrownBy(() -> interceptor.preSend(connectFrame("Bearer " + expiredToken), channel))
                .isInstanceOf(MessageDeliveryException.class)
                .hasMessageContaining("TOKEN_EXPIRED");
    }

    @Test
    void authorizesValidBranchSubscribeAndBlocksCrossTenantWildcardsDuplicatesAndClientSend() {
        User manager = activeUser(Role.MANAGER);
        when(users.findById(USER_ID)).thenReturn(Optional.of(manager));
        Branch branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(RESTAURANT_ID);
        when(access.requireAccessibleBranchForUser(any(AuthUser.class), eq(BRANCH_ID))).thenReturn(branch);
        when(access.requireAccessibleBranchForUser(any(AuthUser.class), eq(OTHER_BRANCH_ID)))
                .thenThrow(ApiException.notFound("BRANCH_NOT_FOUND", "Branch not found in the accessible scope."));

        var attrs = new HashMap<String, Object>();
        attrs.put(TableStatusStompAuthInterceptor.ATTR_TOKEN_EXPIRES_AT, Instant.now().plusSeconds(60));

        // Valid SUBSCRIBE
        interceptor.preSend(subscribeFrame("sess-1", "sub-1", manager,
                TableStatusEventPublisher.branchTopic(BRANCH_ID), attrs), channel);
        assertThat(registry.subscribedBranches("sess-1")).containsExactly(BRANCH_ID);
        assertThat(registry.activeSubscribersForBranch(BRANCH_ID)).isEqualTo(1L);

        // Duplicate SUBSCRIBE to same branch within same session is rejected
        assertThatThrownBy(() -> interceptor.preSend(subscribeFrame("sess-1", "sub-2", manager,
                TableStatusEventPublisher.branchTopic(BRANCH_ID), attrs), channel))
                .isInstanceOf(MessageDeliveryException.class)
                .hasMessageContaining("DUPLICATE_SUBSCRIPTION");

        // Cross-tenant or unassigned branch is rejected
        assertThatThrownBy(() -> interceptor.preSend(subscribeFrame("sess-1", "sub-3", manager,
                TableStatusEventPublisher.branchTopic(OTHER_BRANCH_ID), attrs), channel))
                .isInstanceOf(MessageDeliveryException.class)
                .hasMessageContaining("BRANCH_NOT_FOUND");

        // Wildcard or unsupported topic is rejected
        assertThatThrownBy(() -> interceptor.preSend(subscribeFrame("sess-1", "sub-4", manager,
                "/topic/branches/*/table-status", attrs), channel))
                .isInstanceOf(MessageDeliveryException.class)
                .hasMessageContaining("Unsupported subscription destination");

        // Client SEND frame is always rejected (clients cannot forge events)
        StompHeaderAccessor sendAccessor = StompHeaderAccessor.create(StompCommand.SEND);
        sendAccessor.setDestination(TableStatusEventPublisher.branchTopic(BRANCH_ID));
        sendAccessor.setSessionId("sess-1");
        sendAccessor.setLeaveMutable(true);
        assertThatThrownBy(() -> interceptor.preSend(MessageBuilder.createMessage(new byte[0], sendAccessor.getMessageHeaders()), channel))
                .isInstanceOf(MessageDeliveryException.class)
                .hasMessageContaining("FORBIDDEN");

        // UNSUBSCRIBE cleans up cleanly, allowing resubscribe
        StompHeaderAccessor unsubAccessor = StompHeaderAccessor.create(StompCommand.UNSUBSCRIBE);
        unsubAccessor.setSessionId("sess-1");
        unsubAccessor.setSubscriptionId("sub-1");
        interceptor.preSend(MessageBuilder.createMessage(new byte[0], unsubAccessor.getMessageHeaders()), channel);
        assertThat(registry.subscribedBranches("sess-1")).isEmpty();

        // Expired token on SUBSCRIBE is rejected and session is cleaned up
        var expiredAttrs = new HashMap<String, Object>();
        expiredAttrs.put(TableStatusStompAuthInterceptor.ATTR_TOKEN_EXPIRES_AT, Instant.now().minusSeconds(1));
        assertThatThrownBy(() -> interceptor.preSend(subscribeFrame("sess-1", "sub-5", manager,
                TableStatusEventPublisher.branchTopic(BRANCH_ID), expiredAttrs), channel))
                .isInstanceOf(MessageDeliveryException.class)
                .hasMessageContaining("TOKEN_EXPIRED");
    }

    @Test
    void publisherRetriesTransientBrokerFailuresWithoutRollingBackAndTracksExhaustedDeliveries() throws Exception {
        var executor = Executors.newSingleThreadScheduledExecutor();
        try {
            AtomicInteger attempts = new AtomicInteger();
            CountDownLatch recovered = new CountDownLatch(1);
            TableStatusEventPublisher recoveringPublisher = new TableStatusEventPublisher((dest, event) -> {
                if (attempts.incrementAndGet() < 2) {
                    throw new IllegalStateException("Transient broker glitch");
                }
                recovered.countDown();
            }, executor, 20L);

            recoveringPublisher.publish(sampleEvent());
            assertThat(recovered.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(attempts.get()).isEqualTo(2);
            assertThat(recoveringPublisher.publishedCount()).isEqualTo(1L);
            assertThat(recoveringPublisher.failedDeliveries()).isZero();

            CountDownLatch exhausted = new CountDownLatch(3);
            TableStatusEventPublisher failingPublisher = new TableStatusEventPublisher((dest, event) -> {
                exhausted.countDown();
                throw new IllegalStateException("Broker down");
            }, executor, 20L);

            // Must never throw back to the DB-committed caller
            failingPublisher.publish(sampleEvent());
            assertThat(exhausted.await(2, TimeUnit.SECONDS)).isTrue();
            // Small wait for atomic counter update after final throw
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
            while (failingPublisher.failedDeliveries() == 0 && System.nanoTime() < deadline) {
                Thread.sleep(10);
            }
            assertThat(failingPublisher.failedDeliveries()).isEqualTo(1L);
        } finally {
            executor.shutdownNow();
        }
    }

    private static Message<?> connectFrame(String authHeader) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setSessionId("sess-connect");
        accessor.setSessionAttributes(new HashMap<>());
        accessor.setLeaveMutable(true);
        if (authHeader != null) {
            accessor.setNativeHeader("Authorization", authHeader);
        }
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private static Message<?> subscribeFrame(String sessionId, String subId, User user,
                                             String destination, HashMap<String, Object> attrs) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setSessionId(sessionId);
        accessor.setSubscriptionId(subId);
        accessor.setDestination(destination);
        accessor.setSessionAttributes(attrs);
        accessor.setUser(new UsernamePasswordAuthenticationToken(AuthUser.of(user), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private static User activeUser(Role role) {
        User u = new User();
        u.setId(USER_ID);
        u.setEmail("test@dineaura.vn");
        u.setName("Test User");
        u.setRole(role);
        u.setStatus(User.STATUS_ACTIVE);
        u.setRestaurantId(RESTAURANT_ID);
        u.setBranchId(BRANCH_ID);
        return u;
    }

    private static TableStatusEvent sampleEvent() {
        return new TableStatusEvent(
                UUID.randomUUID().toString(),
                TableStatusEventType.TABLE_OCCUPIED,
                RESTAURANT_ID,
                BRANCH_ID,
                "6748762d9758a962e4dfbd88",
                "Main Hall",
                true,
                true,
                "6748762d9758a962e4dfbd83",
                "T01",
                4,
                TableStatus.OCCUPIED,
                TableStatus.AVAILABLE,
                true,
                false,
                "6748762d9758a962e4dfbd84",
                true,
                0.0,
                1L,
                1L,
                TableStatusTrigger.GUEST_SESSION_OPENED,
                Instant.now()
        );
    }
}
