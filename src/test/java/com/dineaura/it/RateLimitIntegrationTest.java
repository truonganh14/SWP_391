package com.dineaura.it;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Rate limit bat (mac dinh): gioi han theo IP tren API nhay cam va gioi han theo email cho viec gui OTP. */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "ADMIN_EMAIL=",
        "ADMIN_PASSWORD="
})
@AutoConfigureMockMvc
class RateLimitIntegrationTest extends ApiTestSupport {

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_ratelimit"));
    }

    @Test
    void loginIsLimitedPerIpAndCannotBeBypassedWithForwardedForHeader() throws Exception {
        clientIp = "192.0.2.10";
        for (int i = 1; i <= 10; i++) {
            assertThat(login("ghost" + i + "@x.com", "Whatever123").status()).as("lan %d", i).isEqualTo(404);
        }
        Res limited = login("ghost11@x.com", "Whatever123");
        assertThat(limited.status()).isEqualTo(429);
        assertThat(limited.errorCode()).isEqualTo("TOO_MANY_REQUESTS");
        assertThat(limited.json().path("success").asBoolean()).isFalse();
        assertThat(Long.parseLong(limited.header("Retry-After"))).isBetween(1L, 60L);
        assertThat(limited.json().path("retryAfterSeconds").asLong()).isPositive();

        // gia mao X-Forwarded-For khong doi duoc IP (server khong tin header nay khi chua cau hinh proxy)
        extraHeaders.put("X-Forwarded-For", "203.0.113.77");
        assertThat(login("ghost12@x.com", "Whatever123").status()).isEqualTo(429);
        extraHeaders.clear();

        // may khac khong bi anh huong
        clientIp = "192.0.2.11";
        assertThat(login("ghost13@x.com", "Whatever123").status()).isEqualTo(404);
    }

    @Test
    void rateLimitOnlyAppliesToSensitiveRoutes() throws Exception {
        clientIp = "192.0.2.20";
        for (int i = 0; i < 30; i++) {
            assertThat(get("/", null).status()).isNotEqualTo(429);
        }
    }

    @Test
    void signupIsLimitedPerIp() throws Exception {
        clientIp = "192.0.2.30";
        for (int i = 1; i <= 10; i++) {
            assertThat(post("/auth/signup", null,
                    map("email", "bulk" + i + "@x.com", "password", "Passw0rdOk")).status()).isEqualTo(201);
        }
        assertThat(post("/auth/signup", null, map("email", "bulk11@x.com", "password", "Passw0rdOk")).status())
                .isEqualTo(429);
    }

    @Test
    void otpResendIsThrottledPerEmailEvenAcrossDifferentIps() throws Exception {
        clientIp = "192.0.2.40";
        assertThat(post("/auth/signup", null, map("email", "slow@x.com", "password", "Passw0rdOk")).status())
                .isEqualTo(201);
        assertThat(post("/auth/resend-otp", null, map("email", "slow@x.com")).status()).isEqualTo(200);
        int mails = otpMailCount("slow@x.com");

        clientIp = "192.0.2.41";   // doi IP van bi chan: gioi han tinh theo email
        Res tooSoon = post("/auth/resend-otp", null, map("email", "slow@x.com"));
        assertThat(tooSoon.status()).isEqualTo(429);
        assertThat(tooSoon.errorCode()).isEqualTo("OTP_RESEND_TOO_SOON");
        assertThat(Long.parseLong(tooSoon.header("Retry-After"))).isBetween(1L, 60L);
        assertThat(otpMailCount("slow@x.com")).isEqualTo(mails);   // khong gui them

        // email khong ton tai cung bi gioi han y het -> khong lo duoc email nao da dang ky
        clientIp = "192.0.2.42";
        assertThat(post("/auth/resend-otp", null, map("email", "nobody@x.com")).status()).isEqualTo(200);
        clientIp = "192.0.2.43";
        Res unknown = post("/auth/resend-otp", null, map("email", "nobody@x.com"));
        assertThat(unknown.status()).isEqualTo(429);
        assertThat(unknown.errorCode()).isEqualTo("OTP_RESEND_TOO_SOON");
    }

    @Test
    void forgotPasswordIsThrottledPerEmailAndPerIp() throws Exception {
        clientIp = "192.0.2.50";
        assertThat(post("/auth/forgot-password", null, map("email", "reset@x.com")).status()).isEqualTo(200);
        clientIp = "192.0.2.51";
        assertThat(post("/auth/forgot-password", null, map("email", "reset@x.com")).errorCode())
                .isEqualTo("OTP_RESEND_TOO_SOON");

        // 5 yeu cau/10 phut moi IP, du moi lan mot email khac
        clientIp = "192.0.2.52";
        for (int i = 1; i <= 5; i++) {
            assertThat(post("/auth/forgot-password", null, map("email", "mass" + i + "@x.com")).status())
                    .isEqualTo(200);
        }
        Res limited = post("/auth/forgot-password", null, map("email", "mass6@x.com"));
        assertThat(limited.status()).isEqualTo(429);
        assertThat(limited.errorCode()).isEqualTo("TOO_MANY_REQUESTS");
    }
}
