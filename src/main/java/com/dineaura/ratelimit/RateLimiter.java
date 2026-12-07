package com.dineaura.ratelimit;

import com.dineaura.config.AuthProperties;
import com.dineaura.exception.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Bo dem cua so truot (sliding window) trong bo nho: khoa -> cac thoi diem goi gan day.
 * Luu y: dem rieng tung instance, mat khi khoi dong lai. Chay nhieu instance sau load balancer thi can
 * kho dung chung (Redis...). Sau reverse proxy phai bat server.forward-headers-strategy=native de lay dung IP.
 */
@Component
public class RateLimiter {
    private static final int SWEEP_THRESHOLD = 10_000;

    private final boolean enabled;
    private final LongSupplier clockMillis;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Autowired
    public RateLimiter(AuthProperties props) {
        this(props, System::currentTimeMillis);
    }

    RateLimiter(AuthProperties props, LongSupplier clockMillis) {
        this.enabled = props.rateLimit().enabled();
        this.clockMillis = clockMillis;
    }

    /** Ghi nhan mot lan goi voi khoa {@code key}; vuot {@code limit} lan trong {@code window} thi nem 429. */
    public void check(String key, int limit, Duration window) {
        check(key, limit, window, "TOO_MANY_REQUESTS", "Ban thao tac qua nhanh.");
    }

    public void check(String key, int limit, Duration window, String errorCode, String message) {
        if (!enabled) return;
        long now = clockMillis.getAsLong();
        long windowMs = window.toMillis();
        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket());
        synchronized (bucket) {
            bucket.windowMs = windowMs;
            while (!bucket.hits.isEmpty() && bucket.hits.peekFirst() <= now - windowMs) {
                bucket.hits.pollFirst();
            }
            if (bucket.hits.size() >= limit) {
                long retryAfterSeconds = (long) Math.ceil((bucket.hits.peekFirst() + windowMs - now) / 1000.0);
                throw new TooManyRequestsException(errorCode,
                        message + " Vui long thu lai sau " + Math.max(1, retryAfterSeconds) + " giay.",
                        retryAfterSeconds);
            }
            bucket.hits.addLast(now);
        }
        if (buckets.size() > SWEEP_THRESHOLD) {
            sweep(now);
        }
    }

    /** Don cac khoa da het han de bo nho khong phinh ra khi bi quet nhieu IP/email. */
    private void sweep(long now) {
        buckets.entrySet().removeIf(e -> {
            Bucket b = e.getValue();
            synchronized (b) {
                return b.hits.isEmpty() || b.hits.peekLast() <= now - b.windowMs;
            }
        });
    }

    int size() {
        return buckets.size();
    }

    private static final class Bucket {
        final Deque<Long> hits = new ArrayDeque<>();
        long windowMs;
    }
}
