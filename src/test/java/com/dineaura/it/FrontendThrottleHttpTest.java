package com.dineaura.it;

import com.dineaura.model.enums.OtpPurpose;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Gioi han toc do (429) qua HTTP that, voi rate limit BAT nhu luc chay that. Form dang ky / quen mat khau chi hien
 * {@code result.message} cua backend, nen 429 phai (1) co thong bao doc duoc va (2) co header CORS - neu thieu CORS thi
 * trinh duyet bao "Failed to fetch" va form noi "khong ket noi duoc may chu" du backend dang chay.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.socket.enabled=false"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FrontendThrottleHttpTest extends RealHttpTestSupport {
    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_sprint1_throttle"));
    }

    @Test
    @Order(1)
    void askingForAnotherResetOtpRightAwayIsRefusedWithAReadableMessageAndCors() throws Exception {
        String email = "throttle.reset@x.com";
        assertThat(postJson("/auth/signup", null, map("email", email, "password", "Owner1Pass1")).status())
                .isEqualTo(201);
        // dung nhanh het 1 OTP xac thuc de tai khoan dang hoat dong, roi xin ma dat lai mat khau
        assertThat(postJson("/auth/forgot-password", null, map("email", email)).status()).isEqualTo(200);
        assertThat(lastOtp(email, OtpPurpose.RESET_PASSWORD)).matches("\\d{6}");

        Http tooSoon = postJson("/auth/forgot-password", null, map("email", email));

        assertThat(tooSoon.status()).isEqualTo(429);
        assertThat(tooSoon.errorCode()).isEqualTo("OTP_RESEND_TOO_SOON");
        assertThat(tooSoon.message()).isNotBlank();
        // email chua dang ky cung bi chan y het (khong lo tai khoan nao ton tai)
        assertThat(postJson("/auth/forgot-password", null, map("email", "ai.do.chua.co@x.com")).status()).isEqualTo(200);
        assertThat(postJson("/auth/forgot-password", null, map("email", "ai.do.chua.co@x.com")).status()).isEqualTo(429);
    }

    @Test
    @Order(2)
    void resendingTheVerificationEmailTooSoonIsRefusedWithCors() throws Exception {
        String email = "throttle.verify@x.com";
        assertThat(postJson("/auth/signup", null, map("email", email, "password", "Owner1Pass1")).status())
                .isEqualTo(201);

        // lan "gui lai" dau (sau khi dang ky) duoc phep; lan thu hai ngay sau do bi chan 60 giay
        assertThat(postJson("/auth/resend-verify-email", null, map("email", email)).status()).isEqualTo(200);
        Http tooSoon = postJson("/auth/resend-verify-email", null, map("email", email));

        assertThat(tooSoon.status()).isEqualTo(429);
        assertThat(tooSoon.errorCode()).isEqualTo("OTP_RESEND_TOO_SOON");
        assertThat(tooSoon.message()).isNotBlank();
    }

    // Chay CUOI: vong lap nay dung het han muc dang ky cua IP 127.0.0.1 (10 lan / 10 phut).
    @Test
    @Order(3)
    void tooManySignupsFromOneIpGet429WithCors() throws Exception {
        int refused = 0;
        Http last = null;
        for (int i = 1; i <= 15; i++) {
            last = postJson("/auth/signup", null, map("email", "spam" + i + "@x.com", "password", "Owner1Pass1"));
            if (last.status() == 429) {
                refused++;
                break;
            }
        }

        assertThat(refused).as("co bi gioi han khong").isEqualTo(1);
        assertThat(last.errorCode()).isEqualTo("TOO_MANY_REQUESTS");
        assertThat(last.message()).isNotBlank();
        assertThat(last.header("Retry-After")).as("Retry-After").isNotBlank();
    }
}
