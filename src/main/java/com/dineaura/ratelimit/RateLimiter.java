package com.dineaura.ratelimit;

import com.dineaura.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dem so lan goi theo cua so truot, luu trong bo nho (moi lan khoi dong lai thi dem lai tu dau).
 * Vuot gioi han thi nem 429 TOO_MANY_REQUESTS.
 */
@Component
public class RateLimiter {
    private static final int SWEEP_THRESHOLD = 10_000;

    private final boolean enabled;
    private final ConcurrentHashMap<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public RateLimiter(@Value("${app.rate-limit.enabled:true}") boolean enabled) {
        this.enabled = enabled;
    }

    public void check(String key, int limit, Duration window) {
        check(key, limit, window, "TOO_MANY_REQUESTS", "Ban thao tac qua nhanh.");
    }

    public void check(String key, int limit, Duration window, String errorCode, String message) {
        if (!enabled) return;
        long now = System.currentTimeMillis();
        long windowMs = window.toMillis();
        Deque<Long> times = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst() <= now - windowMs) times.pollFirst();
            if (times.size() >= limit) {
                long wait = Math.max(1, (times.peekFirst() + windowMs - now + 999) / 1000);
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, errorCode,
                        message + " Vui long thu lai sau " + wait + " giay.");
            }
            times.addLast(now);
        }
        if (hits.size() > SWEEP_THRESHOLD) {
            hits.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    return e.getValue().isEmpty() || e.getValue().peekLast() <= now - Duration.ofHours(1).toMillis();
                }
            });
        }
    }
}
