package com.dineaura.it;

import com.dineaura.model.enums.OtpPurpose;
import com.dineaura.util.VerificationLinks;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.ConnectException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Cac API Sprint 1 (dang ky, xac thuc email, dang nhap, quen/dat lai/doi mat khau, dang xuat) goi qua HTTP THAT:
 * Tomcat mo cong that, request gui bang java.net.http voi header Origin y het trinh duyet chay Next.js (localhost:3000).
 * Khac MockMvc o cho phai di qua socket + CorsFilter nhu tren may nguoi dung, va kiem tra MOI phan hoi (ke ca loi
 * 400/401/403/404/409/429) deu co header CORS - thieu header nay thi trinh duyet bao "Failed to fetch" giong het
 * khi backend khong chay, du backend da tra loi.
 *
 * Cac buoc phu thuoc nhau theo thu tu (cung mot tai khoan Owner di het vong doi).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.socket.enabled=false",
        // moi request deu den tu 127.0.0.1 nen tat gioi han theo IP; throttle OTP theo email van con hieu luc
        "app.auth.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FrontendSprint1HttpTest extends RealHttpTestSupport {
    static final String EMAIL = "sprint1.owner@x.com";
    static final String PW = "Owner1Pass1";
    static final String RESET_PW = "Owner2Pass2";
    static final String CHANGED_PW = "Owner3Pass3";

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_sprint1_http"));
    }

    // ---- khong co backend ----

    @Test
    @Order(0)
    void callingAPortWithNoBackendRefusesTheConnectionLikeTheReportedError() throws Exception {
        int freePort;
        try (ServerSocket socket = new ServerSocket(0)) {
            freePort = socket.getLocalPort();
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + freePort + "/auth/signup"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}")).build();

        // Day chinh la "net::ERR_CONNECTION_REFUSED" tren trinh duyet: khong co ai lang nghe cong 3800.
        assertThatThrownBy(() -> http.send(request, HttpResponse.BodyHandlers.ofString()))
                .isInstanceOf(ConnectException.class);
    }

    // ---- CORS preflight ----

    @Test
    @Order(1)
    void preflightForEverySprint1EndpointIsAllowedForTheNextJsOrigin() throws Exception {
        String[] paths = {"/auth/signup", "/auth/verify", "/auth/verify-email", "/auth/resend-verify-email",
                "/auth/login", "/auth/refresh", "/auth/logout", "/auth/forgot-password", "/auth/reset-password",
                "/auth/change-password", "/api/users/me", "/api/restaurants/"};
        for (String origin : new String[]{ORIGIN, "http://127.0.0.1:3000"}) {
            for (String path : paths) {
                HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Origin", origin)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "authorization,content-type")
                        .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
                HttpResponse<String> res = http.send(request, HttpResponse.BodyHandlers.ofString());

                assertThat(res.statusCode()).as(origin + " " + path).isEqualTo(200);
                assertThat(res.headers().firstValue("Access-Control-Allow-Origin")).as(origin + " " + path)
                        .contains(origin);
                assertThat(res.headers().firstValue("Access-Control-Allow-Methods").orElse("")).contains("POST");
                assertThat(res.headers().firstValue("Access-Control-Allow-Headers").orElse("").toLowerCase())
                        .contains("content-type").contains("authorization");
            }
        }
    }

    // ---- trang /register ----

    @Test
    @Order(2)
    void registerPageSignupAndItsFailureModes() throws Exception {
        // dung body ma register-form.tsx gui: chi email + password
        Http created = postJson("/auth/signup", null, map("email", EMAIL, "password", PW));
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.json().path("success").asBoolean()).isTrue();

        // mat khau thieu chu / thieu so / qua ngan -> 400 VALIDATION_ERROR, form hien result.message
        for (String weak : new String[]{"12345678", "abcdefgh", "ab1"}) {
            Http bad = postJson("/auth/signup", null, map("email", "weak@x.com", "password", weak));
            assertThat(bad.status()).as(weak).isEqualTo(400);
            assertThat(bad.errorCode()).as(weak).isEqualTo("VALIDATION_ERROR");
            assertThat(bad.json().path("message").asText()).as(weak).isNotBlank();
        }
        assertThat(postJson("/auth/signup", null, map("email", "khong-phai-email", "password", PW)).status())
                .isEqualTo(400);

        // body hong / rong: van phai la 4xx co CORS (form khong duoc roi vao nhanh "khong ket noi")
        assertThat(browser("POST", "/auth/signup", null, "{khong phai json", null).status()).isEqualTo(400);
        assertThat(browser("POST", "/auth/signup", null, null, null).status()).isEqualTo(400);
    }

    // ---- trang /verify ----

    @Test
    @Order(3)
    void verifyPageActivatesTheAccountFromTheEmailLink() throws Exception {
        // chua xac thuc thi login bi chan: login-form hien nut "gui lai email"
        Http early = postJson("/auth/login", null, map("email", EMAIL, "password", PW));
        assertThat(early.status()).isEqualTo(403);
        assertThat(early.errorCode()).isEqualTo("ACCOUNT_NOT_VERIFIED");

        String otp = lastOtp(EMAIL, OtpPurpose.VERIFY_EMAIL);
        assertThat(otp).as("OTP da 'gui' khi dang ky").matches("\\d{6}");

        // verify-email-modal.tsx: POST ?token=... voi Content-Type JSON nhung KHONG co body
        Http noToken = browser("POST", "/auth/verify", null, null, null);
        assertThat(noToken.status()).isEqualTo(400);
        assertThat(noToken.errorCode()).isEqualTo("VERIFICATION_TOKEN_REQUIRED");
        Http garbage = browser("POST", "/auth/verify?token=" + enc("khong-phai-token"), null, null, null);
        assertThat(garbage.status()).isEqualTo(401);
        assertThat(garbage.errorCode()).isEqualTo("VERIFICATION_TOKEN_INVALID");
        Http wrong = browser("POST", "/auth/verify?token=" + enc(VerificationLinks.encode(EMAIL, otherCode(otp))),
                null, null, null);
        assertThat(wrong.status()).isEqualTo(400);
        assertThat(wrong.errorCode()).isEqualTo("INVALID_OTP");

        String link = enc(VerificationLinks.encode(EMAIL, otp));
        assertThat(browser("POST", "/auth/verify?token=" + link, null, null, null).status()).isEqualTo(200);
        // React StrictMode (dev) chay effect 2 lan: lan 2 van phai bao thanh cong, khong hien "that bai"
        assertThat(browser("POST", "/auth/verify?token=" + link, null, null, null).status()).isEqualTo(200);

        // email da duoc dung -> dang ky lai bao trung
        Http duplicate = postJson("/auth/signup", null, map("email", EMAIL, "password", PW));
        assertThat(duplicate.status()).isEqualTo(409);
        assertThat(duplicate.errorCode()).isEqualTo("EMAIL_EXISTS");
    }

    @Test
    @Order(4)
    void resendVerifyEmailAnswersTheSameForKnownAndUnknownAddresses() throws Exception {
        Http known = postJson("/auth/resend-verify-email", null, map("email", EMAIL));
        Http unknown = postJson("/auth/resend-verify-email", null, map("email", "nobody.here@x.com"));

        assertThat(known.status()).isEqualTo(200);
        assertThat(unknown.status()).isEqualTo(200);
        assertThat(unknown.json().path("message").asText()).isEqualTo(known.json().path("message").asText());
        assertThat(otpMailCount("nobody.here@x.com")).isZero();
        assertThat(postJson("/auth/resend-verify-email", null, map("email", "khong-hop-le")).status()).isEqualTo(400);
    }

    // ---- trang /login (server action goi backend) ----

    @Test
    @Order(5)
    void loginAnswersWithTheCodesTheLoginFormMaps() throws Exception {
        Http unknown = postJson("/auth/login", null, map("email", "ghost.user@x.com", "password", PW));
        assertThat(unknown.status()).isEqualTo(404);
        assertThat(unknown.errorCode()).isEqualTo("EMAIL_NOT_FOUND");

        Http wrong = postJson("/auth/login", null, map("email", EMAIL, "password", "Sai1Matkhau"));
        assertThat(wrong.status()).isEqualTo(401);
        assertThat(wrong.errorCode()).isEqualTo("INCORRECT_PASSWORD");

        Http ok = postJson("/auth/login", null, map("email", EMAIL, "password", PW));
        assertThat(ok.status()).isEqualTo(200);
        // login-actions.ts doc o cap ngoai cung
        assertThat(ok.json().path("accessToken").asText()).isNotBlank();
        assertThat(ok.json().path("refreshToken").asText()).isNotBlank();
        assertThat(ok.json().path("errorCode").asText()).isEqualTo("RESTAURANT_NOT_FOUND");
        assertThat(ok.json().path("isFirstLogin").asBoolean()).isFalse();

        Http me = browser("GET", "/api/users/me", ok.json().path("accessToken").asText(), null, null);
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.json().toString()).contains(EMAIL);
    }

    @Test
    @Order(6)
    void protectedEndpointsRejectMissingOrBrokenTokensWithAReadableJson401() throws Exception {
        Http none = browser("GET", "/api/users/me", null, null, null);
        assertThat(none.status()).isEqualTo(401);
        assertThat(none.json().path("success").asBoolean(true)).isFalse();

        Http broken = browser("GET", "/api/users/me", "khong.phai.jwt", null, null);
        assertThat(broken.status()).isEqualTo(401);
    }

    // ---- trang /forgot-password va /reset-password ----

    @Test
    @Order(7)
    void forgotThenResetPasswordWithTheOtpFromTheEmail() throws Exception {
        Http forgot = postJson("/auth/forgot-password", null, map("email", EMAIL));
        assertThat(forgot.status()).isEqualTo(200);
        // email la ai cung tra loi y het (khong lo tai khoan nao ton tai)
        Http forgotUnknown = postJson("/auth/forgot-password", null, map("email", "nobody.at.all@x.com"));
        assertThat(forgotUnknown.status()).isEqualTo(200);
        assertThat(forgotUnknown.json().path("message").asText()).isEqualTo(forgot.json().path("message").asText());
        assertThat(otpMailCount("nobody.at.all@x.com")).isZero();

        // (429 khi xin ma lien tiep duoc kiem tra o FrontendThrottleHttpTest: o day bo gioi han da tat)

        String otp = lastOtp(EMAIL, OtpPurpose.RESET_PASSWORD);
        assertThat(otp).matches("\\d{6}");

        Http wrongOtp = postJson("/auth/reset-password", null,
                map("email", EMAIL, "otp", otherCode(otp), "newPassword", RESET_PW));
        assertThat(wrongOtp.status()).isEqualTo(400);
        assertThat(wrongOtp.errorCode()).isEqualTo("INVALID_OTP");

        // mat khau moi sai dinh dang bi chan truoc khi dung OTP -> OTP van dung duoc o lan sau
        Http weak = postJson("/auth/reset-password", null, map("email", EMAIL, "otp", otp, "newPassword", "12345678"));
        assertThat(weak.status()).isEqualTo(400);
        assertThat(weak.errorCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(postJson("/auth/reset-password", null, map("email", EMAIL, "otp", "12ab56", "newPassword", RESET_PW))
                .status()).isEqualTo(400);

        Http reset = postJson("/auth/reset-password", null, map("email", EMAIL, "otp", otp, "newPassword", RESET_PW));
        assertThat(reset.status()).isEqualTo(200);

        // dung lai OTP da dung -> khong cho
        assertThat(postJson("/auth/reset-password", null, map("email", EMAIL, "otp", otp, "newPassword", CHANGED_PW))
                .status()).isEqualTo(400);

        assertThat(postJson("/auth/login", null, map("email", EMAIL, "password", PW)).errorCode())
                .isEqualTo("INCORRECT_PASSWORD");
        assertThat(postJson("/auth/login", null, map("email", EMAIL, "password", RESET_PW)).status()).isEqualTo(200);
    }

    // ---- trang /change-password (server action) ----

    @Test
    @Order(8)
    void changePasswordSendsOldAndNewPasswordWithTheBearerToken() throws Exception {
        String token = postJson("/auth/login", null, map("email", EMAIL, "password", RESET_PW))
                .json().path("accessToken").asText();

        assertThat(postJson("/auth/change-password", null, map("oldPassword", RESET_PW, "newPassword", CHANGED_PW))
                .status()).isEqualTo(401);

        // sai mat khau hien tai la 400 (khong phai 401) de frontend khong nham voi "phien dang nhap het han"
        Http wrongOld = postJson("/auth/change-password", token, map("oldPassword", "Sai1Matkhau", "newPassword", CHANGED_PW));
        assertThat(wrongOld.status()).isEqualTo(400);
        assertThat(wrongOld.errorCode()).isEqualTo("INCORRECT_PASSWORD");

        Http same = postJson("/auth/change-password", token, map("oldPassword", RESET_PW, "newPassword", RESET_PW));
        assertThat(same.status()).isEqualTo(400);
        assertThat(same.errorCode()).isEqualTo("SAME_PASSWORD");

        Http weak = postJson("/auth/change-password", token, map("oldPassword", RESET_PW, "newPassword", "abc"));
        assertThat(weak.status()).isEqualTo(400);
        assertThat(weak.errorCode()).isEqualTo("VALIDATION_ERROR");

        Http ok = postJson("/auth/change-password", token, map("oldPassword", RESET_PW, "newPassword", CHANGED_PW));
        assertThat(ok.status()).isEqualTo(200);
        assertThat(ok.json().path("accessToken").asText()).isNotBlank();

        assertThat(postJson("/auth/login", null, map("email", EMAIL, "password", RESET_PW)).errorCode())
                .isEqualTo("INCORRECT_PASSWORD");
        assertThat(postJson("/auth/login", null, map("email", EMAIL, "password", CHANGED_PW)).status()).isEqualTo(200);
    }

    // ---- nut Dang xuat (/api/auth/logout cua Next.js goi backend) ----

    @Test
    @Order(9)
    void logoutRevokesTheRefreshTokenWhetherSentInTheBodyOrAsACookie() throws Exception {
        // FE moi: body {refreshToken}
        String refresh = postJson("/auth/login", null, map("email", EMAIL, "password", CHANGED_PW))
                .json().path("refreshToken").asText();
        Http out = browser("POST", "/auth/logout", null, mapper.writeValueAsString(map("refreshToken", refresh)),
                Map.of("Cookie", "refreshToken=" + refresh));
        assertThat(out.status()).isEqualTo(204);
        Http afterLogout = postJson("/auth/refresh", null, map("refreshToken", refresh));
        assertThat(afterLogout.status()).isEqualTo(401);
        assertThat(afterLogout.errorCode()).isEqualTo("INVALID_TOKEN");

        // FE cu / backend Express: chi gui cookie, khong co body
        String refresh2 = postJson("/auth/login", null, map("email", EMAIL, "password", CHANGED_PW))
                .json().path("refreshToken").asText();
        Map<String, String> cookie = new LinkedHashMap<>();
        cookie.put("Cookie", "refreshToken=" + refresh2);
        assertThat(browser("POST", "/auth/logout", null, null, cookie).status()).isEqualTo(204);
        assertThat(postJson("/auth/refresh", null, map("refreshToken", refresh2)).errorCode())
                .isEqualTo("INVALID_TOKEN");

        // dang xuat lan nua / khong co token van la 204 (khong lam hong nut Dang xuat)
        assertThat(browser("POST", "/auth/logout", null, null, null).status()).isEqualTo(204);
        assertThat(postJson("/auth/logout", null, map("refreshToken", "khong.phai.token")).status()).isEqualTo(204);
    }

    @Test
    @Order(10)
    void refreshRotatesTheTokenAndAcceptsTheCookieToo() throws Exception {
        String refresh = postJson("/auth/login", null, map("email", EMAIL, "password", CHANGED_PW))
                .json().path("refreshToken").asText();

        Http viaBody = postJson("/auth/refresh", null, map("refreshToken", refresh));
        assertThat(viaBody.status()).isEqualTo(200);
        String rotated = viaBody.json().path("refreshToken").asText();
        assertThat(rotated).isNotBlank().isNotEqualTo(refresh);
        assertThat(viaBody.json().path("accessToken").asText()).isNotBlank();

        Http viaCookie = browser("POST", "/auth/refresh", null, null, Map.of("Cookie", "refreshToken=" + rotated));
        assertThat(viaCookie.status()).isEqualTo(200);

        Http missing = browser("POST", "/auth/refresh", null, null, null);
        assertThat(missing.status()).isEqualTo(401);
        assertThat(missing.errorCode()).isEqualTo("REFRESH_TOKEN_REQUIRED");
    }

}
