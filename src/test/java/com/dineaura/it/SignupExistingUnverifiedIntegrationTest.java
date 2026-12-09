package com.dineaura.it;

import com.dineaura.model.enums.OtpPurpose;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Dang ky lai bang mot email DA dang ky nhung chua xac thuc (rat hay gap: nhung lan thu truoc mail chua gui duoc).
 * Khong duoc de nguoi dung ket o do ma khong co ma nao: backend gui lai ma xac thuc toi chinh email do, co chong gui
 * don dap, va khong bao gio ghi de mat khau cua tai khoan. Dung gioi han toc do mac dinh (khong tat) de thay co chong don dap.
 */
@SpringBootTest(properties = "app.socket.enabled=false")
@AutoConfigureMockMvc
class SignupExistingUnverifiedIntegrationTest extends ApiTestSupport {
    static final String PW = "Owner1Pass1";

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_signup_existing"));
    }

    @Test
    void signingUpAgainWithAnUnverifiedEmailResendsTheOtpAndNeverOverwritesThePassword() throws Exception {
        String email = "again.unverified@x.com";
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        assertThat(otpMailCount(email)).isEqualTo(1);

        Res again = post("/auth/signup", null, map("email", email, "password", "Hacker1234"));

        assertThat(again.status()).as(again.toString()).isEqualTo(409);
        assertThat(again.errorCode()).isEqualTo("EMAIL_NOT_VERIFIED");
        assertThat(again.json().path("otpResent").asBoolean()).isTrue();
        assertThat(again.json().path("message").asText()).contains("gui lai");
        assertThat(otpMailCount(email)).as("ma xac thuc moi da gui toi email").isEqualTo(2);

        // ma moi dung duoc; mat khau van la mat khau luc dang ky dau tien, khong phai cua ke dang ky lai
        assertThat(post("/auth/verify-email", null, map("email", email, "otp", lastOtp(email, OtpPurpose.VERIFY_EMAIL)))
                .status()).isEqualTo(200);
        assertThat(login(email, "Hacker1234").errorCode()).isEqualTo("INCORRECT_PASSWORD");
        assertThat(login(email, PW).status()).isEqualTo(200);

        // da xac thuc roi thi dang ky lai chi bao email da ton tai, khong gui them gi
        Res exists = post("/auth/signup", null, map("email", email, "password", PW));
        assertThat(exists.errorCode()).isEqualTo("EMAIL_EXISTS");
        assertThat(otpMailCount(email)).isEqualTo(2);
    }

    @Test
    void repeatedSignupsDoNotFloodTheInbox() throws Exception {
        String email = "flood.unverified@x.com";
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).json().path("otpResent").asBoolean())
                .isTrue();

        Res third = post("/auth/signup", null, map("email", email, "password", PW));

        assertThat(third.status()).isEqualTo(409);
        assertThat(third.errorCode()).isEqualTo("EMAIL_NOT_VERIFIED");
        assertThat(third.json().path("otpResent").asBoolean()).as("vua gui xong, chua cho gui tiep").isFalse();
        assertThat(third.json().path("message").asText()).contains("Spam");
        assertThat(otpMailCount(email)).isEqualTo(2);
    }
}
