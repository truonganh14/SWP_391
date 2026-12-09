package com.dineaura.service;

import com.dineaura.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * UC-C04: chan khach bam "Goi nhan vien" lien tuc. Moi phien ban chi goi 1 lan / COOLDOWN.
 * Luu trong bo nho (du cho 1 instance); chay nhieu instance thi chuyen sang Redis.
 */
@Component
public class CallStaffThrottle {
    public static final Duration COOLDOWN = Duration.ofSeconds(60);

    private final ConcurrentHashMap<String, Instant> lastCall = new ConcurrentHashMap<>();

    /** Ghi nhan mot lan goi; nem 429 neu phien vua goi trong COOLDOWN. */
    public void acquire(String sessionId) {
        Instant now = Instant.now();
        Instant[] blockedUntil = new Instant[1];
        lastCall.compute(sessionId, (k, prev) -> {
            if (prev != null && prev.plus(COOLDOWN).isAfter(now)) {
                blockedUntil[0] = prev.plus(COOLDOWN);
                return prev;
            }
            return now;
        });
        if (blockedUntil[0] != null) {
            long wait = Math.max(1, Duration.between(now, blockedUntil[0]).toSeconds());
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS",
                    "Too many requests. Please wait " + wait + " seconds before calling staff again.");
        }
        if (lastCall.size() > 10_000) {
            lastCall.values().removeIf(t -> t.plus(COOLDOWN).isBefore(now));
        }
    }

    /** Hoan lai luot goi khi xu ly that bai (vd chi nhanh vua bi tat). */
    public void release(String sessionId) {
        lastCall.remove(sessionId);
    }
}
