package com.dineaura.realtime;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Tracks active branch table-status subscriptions per WebSocket session,
 * prevents duplicate branch subscriptions within a session, and guarantees cleanup on unsubscribe/disconnect.
 */
@Slf4j
@Component
public class TableStatusSubscriptionRegistry {
    private final Map<String, Map<String, String>> sessionSubscriptions = new ConcurrentHashMap<>();

    /**
     * Registers a subscription (sessionId, subscriptionId -> branchId).
     * Returns false if this session already holds an active subscription to the same branchId.
     */
    public boolean register(String sessionId, String subscriptionId, String branchId) {
        if (sessionId == null || subscriptionId == null || branchId == null) {
            return false;
        }
        Map<String, String> subs = sessionSubscriptions.computeIfAbsent(sessionId, ignored -> new ConcurrentHashMap<>());
        synchronized (subs) {
            if (subs.containsValue(branchId)) {
                return false;
            }
            subs.put(subscriptionId, branchId);
            return true;
        }
    }

    public void unregister(String sessionId, String subscriptionId) {
        if (sessionId == null || subscriptionId == null) {
            return;
        }
        Map<String, String> subs = sessionSubscriptions.get(sessionId);
        if (subs == null) {
            return;
        }
        synchronized (subs) {
            subs.remove(subscriptionId);
            if (subs.isEmpty()) {
                sessionSubscriptions.remove(sessionId, subs);
            }
        }
    }

    public void removeSession(String sessionId) {
        if (sessionId != null) {
            sessionSubscriptions.remove(sessionId);
        }
    }

    public Set<String> subscribedBranches(String sessionId) {
        Map<String, String> subs = sessionSubscriptions.get(sessionId);
        if (subs == null) {
            return Set.of();
        }
        return Set.copyOf(subs.values());
    }

    public long activeSubscribersForBranch(String branchId) {
        if (branchId == null) {
            return 0L;
        }
        return sessionSubscriptions.values().stream()
                .filter(subs -> subs.containsValue(branchId))
                .count();
    }

    public int activeSessionCount() {
        return sessionSubscriptions.size();
    }

    public Set<String> allTrackedBranchIds() {
        return sessionSubscriptions.values().stream()
                .flatMap(subs -> subs.values().stream())
                .collect(Collectors.toUnmodifiableSet());
    }

    @EventListener
    public void onUnsubscribe(SessionUnsubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        unregister(accessor.getSessionId(), accessor.getSubscriptionId());
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        removeSession(event.getSessionId());
    }
}
