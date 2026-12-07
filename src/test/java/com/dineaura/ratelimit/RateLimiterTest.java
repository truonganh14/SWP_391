package com.dineaura.ratelimit;

import com.dineaura.config.AuthProperties;
import com.dineaura.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimiterTest {
    final AtomicLong now = new AtomicLong(1_000_000);
    final Duration window = Duration.ofSeconds(60);

    private static AuthProperties props(boolean enabled) {
        return new AuthProperties(new AuthProperties.Otp(Duration.ofMinutes(10), Duration.ofSeconds(60), 5, 5),
                new AuthProperties.Lockout(5, Duration.ofMinutes(15)), new AuthProperties.RateLimit(enabled),
                new AuthProperties.Captcha(true, 5, Duration.ofMinutes(5)));
    }

    private RateLimiter limiter() {
        return new RateLimiter(props(true), now::get);
    }

    @Test
    void allowsUpToTheLimitThenRejectsWithRetryAfter() {
        RateLimiter limiter = limiter();
        for (int i = 0; i < 3; i++) {
            limiter.check("login:1.1.1.1", 3, window);
            now.addAndGet(1_000);
        }

        assertThatThrownBy(() -> limiter.check("login:1.1.1.1", 3, window))
                .isInstanceOfSatisfying(TooManyRequestsException.class, e -> {
                    assertThat(e.getStatus().value()).isEqualTo(429);
                    assertThat(e.getErrorCode()).isEqualTo("TOO_MANY_REQUESTS");
                    // hit dau tien o t=0, cua so 60s, hien tai t=3s -> con 57s
                    assertThat(e.getRetryAfterSeconds()).isEqualTo(57);
                });
    }

    @Test
    void windowSlidesSoOldHitsStopCounting() {
        RateLimiter limiter = limiter();
        limiter.check("k", 2, window);
        now.addAndGet(30_000);
        limiter.check("k", 2, window);
        assertThatThrownBy(() -> limiter.check("k", 2, window)).isInstanceOf(TooManyRequestsException.class);

        now.addAndGet(30_001);   // hit dau tien (t=0) da ra khoi cua so 60s
        assertThatCode(() -> limiter.check("k", 2, window)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.check("k", 2, window)).isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void rejectedCallsAreNotCountedSoTheClientRecoversOnSchedule() {
        RateLimiter limiter = limiter();
        limiter.check("k", 1, window);
        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> limiter.check("k", 1, window)).isInstanceOf(TooManyRequestsException.class);
        }
        now.addAndGet(60_001);

        assertThatCode(() -> limiter.check("k", 1, window)).doesNotThrowAnyException();
    }

    @Test
    void keysAreIndependent() {
        RateLimiter limiter = limiter();
        limiter.check("login:1.1.1.1", 1, window);

        assertThatCode(() -> limiter.check("login:2.2.2.2", 1, window)).doesNotThrowAnyException();
        assertThatCode(() -> limiter.check("signup:1.1.1.1", 1, window)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.check("login:1.1.1.1", 1, window))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void customErrorCodeAndMessageAreUsed() {
        RateLimiter limiter = limiter();
        limiter.check("otp:a@x.com", 1, window, "OTP_LIMIT_REACHED", "Da gui qua nhieu ma.");

        assertThatThrownBy(() -> limiter.check("otp:a@x.com", 1, window, "OTP_LIMIT_REACHED", "Da gui qua nhieu ma."))
                .isInstanceOfSatisfying(TooManyRequestsException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo("OTP_LIMIT_REACHED");
                    assertThat(e.getMessage()).startsWith("Da gui qua nhieu ma.");
                });
    }

    @Test
    void disabledLimiterNeverRejects() {
        RateLimiter limiter = new RateLimiter(props(false), now::get);

        for (int i = 0; i < 100; i++) {
            limiter.check("k", 1, window);
        }
        assertThat(limiter.size()).isZero();
    }

    @Test
    void expiredBucketsAreSweptSoMemoryDoesNotGrowForever() {
        RateLimiter limiter = limiter();
        for (int i = 0; i < 10_001; i++) {
            limiter.check("ip-" + i, 5, window);
        }
        assertThat(limiter.size()).isEqualTo(10_001);

        now.addAndGet(61_000);
        limiter.check("fresh", 5, window);   // vuot nguong -> don cac khoa da het han

        assertThat(limiter.size()).isLessThan(100);
    }
}
