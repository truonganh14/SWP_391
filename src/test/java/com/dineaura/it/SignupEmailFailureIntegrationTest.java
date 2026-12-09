package com.dineaura.it;

import com.dineaura.exception.ApiException;
import com.dineaura.model.Otp;
import com.dineaura.model.User;
import com.dineaura.model.enums.OtpPurpose;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;

/**
 * Dang ky / gui lai ma khi KHONG gui duoc email: nguoi dung phai nhan duoc loi ro rang (ma loi + ly do + goi y),
 * khong duoc de lai tai khoan "treo", va khong lam hong ma OTP cu dang con hieu luc.
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "app.auth.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
class SignupEmailFailureIntegrationTest extends ApiTestSupport {
    static final String PW = "Owner1Pass1";

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_signup_mail_fail"));
    }

    @AfterEach
    void mailWorksAgain() {
        Mockito.doNothing().when(emailService).sendOtpNow(any(), any(), any(), any());
    }

    private void mailFails(HttpStatus status, String errorCode) {
        Mockito.doThrow(new ApiException(status, errorCode, "Khong gui duoc email xac thuc qua Gmail API.")
                        .with("reason", "Google tu choi refresh token (400): invalid_grant")
                        .with("hint", "Cap lai GOOGLE_REFRESH_TOKEN"))
                .when(emailService).sendOtpNow(any(), any(), any(), any());
    }

    private User user(String email) {
        return mongo.findOne(Query.query(Criteria.where("email").is(email)), User.class);
    }

    private Otp otp(String email) {
        return mongo.findOne(Query.query(Criteria.where("email").is(email)
                .and("purpose").is(OtpPurpose.VERIFY_EMAIL)), Otp.class);
    }

    @Test
    void signupTellsTheUserWhyTheOtpCouldNotBeSentAndLeavesNoAccountBehind() throws Exception {
        String email = "mail.down@x.com";
        mailFails(HttpStatus.BAD_GATEWAY, "EMAIL_SEND_FAILED");

        Res res = post("/auth/signup", null, map("email", email, "password", PW));

        assertThat(res.status()).as(res.toString()).isEqualTo(502);
        assertThat(res.errorCode()).isEqualTo("EMAIL_SEND_FAILED");
        assertThat(res.json().path("message").asText()).contains("email");
        assertThat(res.json().path("reason").asText()).contains("invalid_grant");
        assertThat(res.json().path("hint").asText()).contains("GOOGLE_REFRESH_TOKEN");
        assertThat(user(email)).as("khong de lai tai khoan chua xac thuc").isNull();
        assertThat(otp(email)).as("khong luu ma OTP khong ai nhan duoc").isNull();

        // sua xong cau hinh email -> dang ky lai CUNG email binh thuong (khong bi EMAIL_NOT_VERIFIED)
        mailWorksAgain();
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        String code = lastOtp(email, OtpPurpose.VERIFY_EMAIL);
        assertThat(post("/auth/verify-email", null, map("email", email, "otp", code)).status()).isEqualTo(200);
        assertThat(login(email, PW).status()).isEqualTo(200);
    }

    @Test
    void signupReportsThatEmailIsNotConfigured() throws Exception {
        mailFails(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_NOT_CONFIGURED");

        Res res = post("/auth/signup", null, map("email", "no.config@x.com", "password", PW));

        assertThat(res.status()).isEqualTo(503);
        assertThat(res.errorCode()).isEqualTo("EMAIL_NOT_CONFIGURED");
        assertThat(user("no.config@x.com")).isNull();
    }

    @Test
    void aFailedResendReportsTheErrorAndKeepsTheOlderOtpUsable() throws Exception {
        String email = "resend.fail@x.com";
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        String firstCode = lastOtp(email, OtpPurpose.VERIFY_EMAIL);

        mailFails(HttpStatus.BAD_GATEWAY, "EMAIL_SEND_FAILED");
        Res resend = post("/auth/resend-verify-email", null, map("email", email));

        assertThat(resend.status()).as(resend.toString()).isEqualTo(502);
        assertThat(resend.errorCode()).isEqualTo("EMAIL_SEND_FAILED");
        assertThat(resend.json().path("reason").asText()).isNotBlank();
        // ma gui lan dau (da toi hop thu) van dung duoc vi lan gui lai that bai khong ghi de gi ca
        assertThat(post("/auth/verify-email", null, map("email", email, "otp", firstCode)).status()).isEqualTo(200);
    }

    @Test
    void resendStaysSilentForUnknownAndAlreadyVerifiedAddressesEvenWhileMailIsDown() throws Exception {
        String verified = "already.verified@x.com";
        assertThat(post("/auth/signup", null, map("email", verified, "password", PW)).status()).isEqualTo(201);
        post("/auth/verify-email", null, map("email", verified, "otp", lastOtp(verified, OtpPurpose.VERIFY_EMAIL)));
        mailFails(HttpStatus.BAD_GATEWAY, "EMAIL_SEND_FAILED");

        assertThat(post("/auth/resend-verify-email", null, map("email", "nobody@x.com")).status()).isEqualTo(200);
        assertThat(post("/auth/resend-verify-email", null, map("email", verified)).status()).isEqualTo(200);
    }

    @Test
    void signingUpAgainWithAnUnverifiedEmailWhileMailIsDownReportsTheMailErrorToo() throws Exception {
        String email = "retry.mail.down@x.com";
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        mailFails(HttpStatus.BAD_GATEWAY, "EMAIL_SEND_FAILED");

        Res again = post("/auth/signup", null, map("email", email, "password", PW));

        assertThat(again.status()).as(again.toString()).isEqualTo(502);
        assertThat(again.errorCode()).isEqualTo("EMAIL_SEND_FAILED");
        assertThat(user(email)).as("tai khoan cu giu nguyen, khong bi xoa").isNotNull();
    }

    @Test
    void forgotPasswordKeepsItsIdenticalAnswerForEveryAddressWhileMailIsDown() throws Exception {
        String email = "forgot.down@x.com";
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        post("/auth/verify-email", null, map("email", email, "otp", lastOtp(email, OtpPurpose.VERIFY_EMAIL)));
        mailFails(HttpStatus.BAD_GATEWAY, "EMAIL_SEND_FAILED");

        Res known = post("/auth/forgot-password", null, map("email", email));
        Res unknown = post("/auth/forgot-password", null, map("email", "ghost.down@x.com"));

        assertThat(known.status()).isEqualTo(200);
        assertThat(unknown.status()).isEqualTo(200);
        assertThat(known.json().path("message").asText()).isEqualTo(unknown.json().path("message").asText());
    }
}
