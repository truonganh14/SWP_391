package com.dineaura.it;

import com.dineaura.model.Otp;
import com.dineaura.model.RefreshSession;
import com.dineaura.model.User;
import com.dineaura.model.enums.OtpPurpose;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Luong tai khoan tu dau den cuoi qua HTTP that (MockMvc + MongoDB gia lap): dang ky + OTP, dang nhap, xoay vong
 * refresh token, khoa tam khi nhap sai, quen / doi mat khau, dang xuat. Cac buoc phu thuoc nhau theo thu tu.
 * Rate limit tat o day (xem RateLimitIntegrationTest).
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "ADMIN_EMAIL=admin@dineaura.test",
        "ADMIN_PASSWORD=AdminPass123",
        "app.auth.rate-limit.enabled=false",
        // test khoa tam o day khong lien quan captcha: tat captcha va khoa o lan sai thu 5 nhu truoc
        "app.auth.captcha.enabled=false",
        "app.auth.lockout.max-failed-attempts=5"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AuthFlowIntegrationTest extends ApiTestSupport {
    static final String ADMIN = "admin@dineaura.test";
    static final String ADMIN_PW = "AdminPass123";
    static final String OWNER1 = "owner1@x.com";
    static final String OWNER1_PW = "Owner1Pass1";
    static final String OWNER2 = "owner2@x.com";
    static final String OWNER2_PW = "Owner2Pass1";

    String owner2Id;
    String adminToken;

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_auth"));
    }

    private Res signup(String email, String password) throws Exception {
        return post("/auth/signup", null, map("email", email, "password", password, "name", "Chu Quan"));
    }

    // ---------------------------------------------------------------------------------------------

    @Test
    @Order(1)
    void seededSuperAdminCanLoginAndRoutesAreProtected() throws Exception {
        Res res = login(ADMIN, ADMIN_PW);

        assertThat(res.status()).isEqualTo(200);
        assertThat(res.data().path("user").path("role").asText()).isEqualTo("ADMIN");
        adminToken = res.json().path("accessToken").asText();
        assertThat(adminToken).isNotBlank().isEqualTo(res.data().path("accessToken").asText());
        assertThat(res.json().toString()).doesNotContain("password").doesNotContain("$2");

        assertThat(get("/api/admin/users", null).status()).isEqualTo(401);
        assertThat(get("/api/admin/users", null).errorCode()).isEqualTo("NOT_LOGGED_IN");
        Res garbage = get("/api/admin/users", "not.a.jwt");
        assertThat(garbage.status()).isEqualTo(401);
        assertThat(garbage.errorCode()).isEqualTo("INVALID_TOKEN");
        assertThat(get("/api/admin/users", adminToken).status()).isEqualTo(200);
    }

    @Test
    @Order(2)
    void signupRejectsBadEmailsAndWeakPasswords() throws Exception {
        assertThat(signup("not-an-email", "Abcdef12").status()).isEqualTo(400);
        assertThat(signup("a@x.com", "short1").status()).isEqualTo(400);          // < 8 ky tu
        assertThat(signup("a@x.com", "onlyletters").status()).isEqualTo(400);     // khong co so
        assertThat(signup("a@x.com", "123456789").status()).isEqualTo(400);       // khong co chu
        assertThat(signup("a@x.com", "A1" + "x".repeat(71)).status()).isEqualTo(400);   // > 72 ky tu
        assertThat(mongo.count(new Query(Criteria.where("email").is("a@x.com")), User.class)).isZero();
    }

    @Test
    @Order(3)
    void signupThenVerifyEmailWithOtp() throws Exception {
        Res created = signup("Owner1@X.com", OWNER1_PW);   // email duoc chuan hoa
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.data().path("email").asText()).isEqualTo(OWNER1);
        assertThat(created.data().path("role").asText()).isEqualTo("OWNER");
        assertThat(created.data().path("isVerified").asBoolean()).isFalse();
        assertThat(created.json().toString()).doesNotContain("password").doesNotContain("$2");

        String otp = lastOtp(OWNER1, OtpPurpose.VERIFY_EMAIL);
        assertThat(otp).matches("\\d{6}");
        // OTP chi luu dang hash
        assertThat(mongo.findAll(Otp.class)).filteredOn(o -> OWNER1.equals(o.getEmail()))
                .allSatisfy(o -> assertThat(o.getCodeHash()).isNotEqualTo(otp).startsWith("$2"));

        // chua xac thuc: dang ky lai bi chan (khong ghi de mat khau), dang nhap bi chan
        Res again = signup(OWNER1, "Hacker1234");
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.errorCode()).isEqualTo("EMAIL_NOT_VERIFIED");
        // ... nhung ma xac thuc duoc gui lai toi chinh email do (ma moi thay ma cu)
        assertThat(again.json().path("otpResent").asBoolean()).isTrue();
        String freshOtp = lastOtp(OWNER1, OtpPurpose.VERIFY_EMAIL);
        Res early = login(OWNER1, OWNER1_PW);
        assertThat(early.status()).isEqualTo(403);
        assertThat(early.errorCode()).isEqualTo("ACCOUNT_NOT_VERIFIED");
        assertThat(login("ghost@x.com", OWNER1_PW).errorCode()).isEqualTo("EMAIL_NOT_FOUND");

        Res wrong = post("/auth/verify-email", null, map("email", OWNER1, "otp", otherCode(freshOtp)));
        assertThat(wrong.status()).isEqualTo(400);
        assertThat(wrong.errorCode()).isEqualTo("INVALID_OTP");
        assertThat(post("/auth/verify-email", null, map("email", OWNER1, "otp", "12ab")).status()).isEqualTo(400);

        Res ok = post("/auth/verify-email", null, map("email", OWNER1, "otp", freshOtp));
        assertThat(ok.status()).isEqualTo(200);
        assertThat(ok.data().path("isVerified").asBoolean()).isTrue();

        // ma chi dung mot lan
        assertThat(post("/auth/verify-email", null, map("email", OWNER1, "otp", freshOtp)).errorCode())
                .isEqualTo("INVALID_OTP");
        assertThat(signup(OWNER1, OWNER1_PW).errorCode()).isEqualTo("EMAIL_EXISTS");

        // mat khau cu cua nguoi ghi de khong co tac dung; chinh chu dang nhap duoc (khong phan biet hoa thuong)
        assertThat(login(OWNER1, "Hacker1234").errorCode()).isEqualTo("INCORRECT_PASSWORD");
        assertThat(login("OWNER1@x.COM", OWNER1_PW).status()).isEqualTo(200);
    }

    @Test
    @Order(4)
    void otpIsDestroyedAfterTooManyWrongGuessesOrExpiry() throws Exception {
        Res created = signup(OWNER2, OWNER2_PW);
        owner2Id = created.data().path("_id").asText();
        String otp = lastOtp(OWNER2, OtpPurpose.VERIFY_EMAIL);

        for (int i = 1; i <= 4; i++) {
            assertThat(post("/auth/verify-email", null, map("email", OWNER2, "otp", otherCode(otp))).errorCode())
                    .as("lan sai thu %d", i).isEqualTo("INVALID_OTP");
        }
        // lan sai thu 5: ma bi huy, ke ca sau do nhap dung cung khong con tac dung
        assertThat(post("/auth/verify-email", null, map("email", OWNER2, "otp", otherCode(otp))).errorCode())
                .isEqualTo("OTP_TOO_MANY_ATTEMPTS");
        assertThat(post("/auth/verify-email", null, map("email", OWNER2, "otp", otp)).errorCode())
                .isEqualTo("INVALID_OTP");

        // xin ma moi (phan hoi nhu nhau cho email la, khong gui thu nao)
        int before = otpMailCount(OWNER2);
        Res resend = post("/auth/resend-otp", null, map("email", OWNER2));
        Res unknown = post("/auth/resend-otp", null, map("email", "nobody@x.com"));
        assertThat(resend.status()).isEqualTo(200);
        assertThat(unknown.status()).isEqualTo(200);
        assertThat(unknown.json().path("message").asText()).isEqualTo(resend.json().path("message").asText());
        assertThat(otpMailCount(OWNER2)).isEqualTo(before + 1);
        assertThat(otpMailCount("nobody@x.com")).isZero();

        // het han
        String fresh = lastOtp(OWNER2, OtpPurpose.VERIFY_EMAIL);
        mongo.updateFirst(new Query(Criteria.where("email").is(OWNER2)),
                new Update().set("expiresAt", Instant.now().minusSeconds(5)), Otp.class);
        assertThat(post("/auth/verify-email", null, map("email", OWNER2, "otp", fresh)).errorCode())
                .isEqualTo("OTP_EXPIRED");

        post("/auth/resend-otp", null, map("email", OWNER2));
        String valid = lastOtp(OWNER2, OtpPurpose.VERIFY_EMAIL);
        assertThat(valid).isNotEqualTo(fresh);
        assertThat(post("/auth/verify-email", null, map("email", OWNER2, "otp", valid)).status()).isEqualTo(200);
    }

    @Test
    @Order(5)
    void refreshTokensRotateAndReuseIsDetected() throws Exception {
        Res first = login(OWNER1, OWNER1_PW);
        assertThat(first.data().path("isFirstLogin").asBoolean()).isFalse();
        assertThat(first.data().path("user").path("email").asText()).isEqualTo(OWNER1);
        String access1 = first.json().path("accessToken").asText();
        String refresh1 = first.json().path("refreshToken").asText();
        assertThat(get("/api/users/me", access1).data().path("email").asText()).isEqualTo(OWNER1);

        Res rotated = post("/auth/refresh", null, map("refreshToken", refresh1));
        assertThat(rotated.status()).isEqualTo(200);
        String refresh2 = rotated.json().path("refreshToken").asText();
        assertThat(refresh2).isNotEqualTo(refresh1);
        assertThat(get("/api/users/me", rotated.json().path("accessToken").asText()).status()).isEqualTo(200);

        // refresh song song (tab thu hai) trong thoi gian ngoai le van thanh cong
        assertThat(post("/auth/refresh", null, map("refreshToken", refresh1)).status()).isEqualTo(200);

        // token la / sai loai / thieu
        assertThat(post("/auth/refresh", null, map("refreshToken", "garbage")).errorCode()).isEqualTo("INVALID_TOKEN");
        assertThat(post("/auth/refresh", null, map("refreshToken", access1)).errorCode()).isEqualTo("INVALID_TOKEN");
        assertThat(post("/auth/refresh", null, map()).errorCode()).isEqualTo("REFRESH_TOKEN_REQUIRED");

        // het thoi gian ngoai le: dung lai token cu = nghi bi danh cap -> thu hoi MOI phien cua user
        mongo.updateFirst(new Query(Criteria.where("jti").is(jti(refresh1))),
                new Update().set("rotatedAt", Instant.now().minusSeconds(60)), RefreshSession.class);
        Res reused = post("/auth/refresh", null, map("refreshToken", refresh1));
        assertThat(reused.status()).isEqualTo(401);
        assertThat(reused.errorCode()).isEqualTo("REFRESH_TOKEN_REUSED");
        assertThat(post("/auth/refresh", null, map("refreshToken", refresh2)).errorCode()).isEqualTo("INVALID_TOKEN");
    }

    @Test
    @Order(6)
    void logoutRevokesTheRefreshTokenImmediately() throws Exception {
        Res session = login(OWNER1, OWNER1_PW);
        String refresh = session.json().path("refreshToken").asText();

        assertThat(post("/auth/logout", null, map("refreshToken", refresh)).status()).isEqualTo(204);
        // khong co thoi gian ngoai le cho token da dang xuat
        Res after = post("/auth/refresh", null, map("refreshToken", refresh));
        assertThat(after.status()).isEqualTo(401);
        assertThat(after.errorCode()).isEqualTo("INVALID_TOKEN");

        // dang xuat luon thanh cong, ke ca khi khong co / sai token
        assertThat(post("/auth/logout", null, map("refreshToken", "garbage")).status()).isEqualTo(204);
        assertThat(post("/auth/logout", null, null).status()).isEqualTo(204);
    }

    @Test
    @Order(7)
    void accountIsLockedTemporarilyAfterRepeatedWrongPasswords() throws Exception {
        for (int i = 1; i <= 4; i++) {
            Res wrong = login(OWNER2, "Wrong" + i + "pass");
            assertThat(wrong.status()).isEqualTo(401);
            assertThat(wrong.errorCode()).isEqualTo("INCORRECT_PASSWORD");
            assertThat(wrong.json().path("message").asText()).contains("Con " + (5 - i) + " lan");
        }
        Res locked = login(OWNER2, "Wrong5pass");
        assertThat(locked.status()).isEqualTo(429);
        assertThat(locked.errorCode()).isEqualTo("ACCOUNT_TEMPORARILY_LOCKED");
        assertThat(Long.parseLong(locked.header("Retry-After"))).isBetween(60L, 15 * 60L);
        assertThat(locked.json().path("retryAfterSeconds").asLong()).isPositive();

        // dang khoa: mat khau DUNG cung bi chan (ke tan cong khong do duoc mat khau trong luc khoa)
        assertThat(login(OWNER2, OWNER2_PW).status()).isEqualTo(429);

        // Super Admin thay trang thai khoa tam va mo khoa duoc
        Res view = get("/api/admin/users/" + owner2Id, adminToken);
        assertThat(view.data().path("temporarilyLocked").asBoolean()).isTrue();
        assertThat(patch("/api/admin/users/" + owner2Id + "/status", adminToken, map("isActive", true)).status())
                .isEqualTo(200);
        assertThat(get("/api/admin/users/" + owner2Id, adminToken).data().path("temporarilyLocked").asBoolean())
                .isFalse();
        assertThat(login(OWNER2, OWNER2_PW).status()).isEqualTo(200);

        // dang nhap dung xoa bo dem: 3 sai + 1 dung + 4 sai van chua bi khoa
        for (int i = 0; i < 3; i++) login(OWNER2, "Nope" + i + "pass");
        assertThat(login(OWNER2, OWNER2_PW).status()).isEqualTo(200);
        for (int i = 0; i < 4; i++) {
            assertThat(login(OWNER2, "Nope" + i + "pass").status()).isEqualTo(401);
        }
        assertThat(login(OWNER2, OWNER2_PW).status()).isEqualTo(200);
    }

    @Test
    @Order(8)
    void forgotThenResetPasswordRevokesEverySession() throws Exception {
        int before = otpMailCount("nobody@x.com");
        Res unknown = post("/auth/forgot-password", null, map("email", "nobody@x.com"));
        Res known = post("/auth/forgot-password", null, map("email", OWNER2));
        assertThat(unknown.status()).isEqualTo(200);
        assertThat(known.status()).isEqualTo(200);
        assertThat(unknown.json().path("message").asText()).isEqualTo(known.json().path("message").asText());
        assertThat(otpMailCount("nobody@x.com")).isEqualTo(before);   // khong gui cho email la

        String otp = lastOtp(OWNER2, OtpPurpose.RESET_PASSWORD);
        assertThat(otp).matches("\\d{6}");

        Res old = login(OWNER2, OWNER2_PW);
        String oldAccess = old.json().path("accessToken").asText();
        String oldRefresh = old.json().path("refreshToken").asText();
        pause();

        assertThat(post("/auth/reset-password", null, map("email", OWNER2, "otp", otherCode(otp),
                "newPassword", "NewPass2024")).errorCode()).isEqualTo("INVALID_OTP");
        assertThat(post("/auth/reset-password", null, map("email", OWNER2, "otp", otp,
                "newPassword", "weak")).status()).isEqualTo(400);

        // (hai lan sai/validate o tren da tieu ton luot thu nhung chua huy ma)
        Res reset = post("/auth/reset-password", null, map("email", OWNER2, "otp", otp, "newPassword", "NewPass2024"));
        assertThat(reset.status()).isEqualTo(200);

        Res staleAccess = get("/api/users/me", oldAccess);
        assertThat(staleAccess.status()).isEqualTo(401);
        assertThat(staleAccess.errorCode()).isEqualTo("TOKEN_REVOKED");
        assertThat(post("/auth/refresh", null, map("refreshToken", oldRefresh)).status()).isEqualTo(401);
        assertThat(login(OWNER2, OWNER2_PW).errorCode()).isEqualTo("INCORRECT_PASSWORD");
        assertThat(login(OWNER2, "NewPass2024").status()).isEqualTo(200);

        // OTP dung mot lan; khong dung lam OTP xac thuc email
        assertThat(post("/auth/reset-password", null, map("email", OWNER2, "otp", otp,
                "newPassword", "Another2024")).errorCode()).isEqualTo("INVALID_OTP");
    }

    @Test
    @Order(9)
    void changePasswordKeepsOnlyTheCurrentSession() throws Exception {
        Res session = login(OWNER2, "NewPass2024");
        String access = session.json().path("accessToken").asText();
        String refresh = session.json().path("refreshToken").asText();
        pause();

        // mat khau hien tai sai -> 400 (khong phai 401 de frontend khong tuong het phien)
        Res wrong = put("/api/users/me/password", access, map("currentPassword", "Wrong1234", "newPassword", "Brand2024x"));
        assertThat(wrong.status()).isEqualTo(400);
        assertThat(wrong.errorCode()).isEqualTo("INCORRECT_PASSWORD");
        assertThat(put("/api/users/me/password", access, map("currentPassword", "NewPass2024",
                "newPassword", "NewPass2024")).errorCode()).isEqualTo("SAME_PASSWORD");
        assertThat(put("/api/users/me/password", access, map("currentPassword", "NewPass2024",
                "newPassword", "weak")).status()).isEqualTo(400);
        assertThat(put("/api/users/me/password", null, map("currentPassword", "x", "newPassword", "Brand2024x"))
                .status()).isEqualTo(401);

        Res changed = put("/api/users/me/password", access,
                map("currentPassword", "NewPass2024", "newPassword", "Brand2024x"));
        assertThat(changed.status()).isEqualTo(200);
        String newAccess = changed.json().path("accessToken").asText();
        String newRefresh = changed.json().path("refreshToken").asText();

        assertThat(get("/api/users/me", access).errorCode()).isEqualTo("TOKEN_REVOKED");
        assertThat(post("/auth/refresh", null, map("refreshToken", refresh)).status()).isEqualTo(401);
        assertThat(get("/api/users/me", newAccess).status()).isEqualTo(200);   // phien hien tai di tiep duoc
        assertThat(post("/auth/refresh", null, map("refreshToken", newRefresh)).status()).isEqualTo(200);
        assertThat(login(OWNER2, "NewPass2024").status()).isEqualTo(401);
        assertThat(login(OWNER2, "Brand2024x").status()).isEqualTo(200);
    }

    @Test
    @Order(10)
    void signOutEverywhereKillsAccessAndRefreshTokens() throws Exception {
        Res a = login(OWNER2, "Brand2024x");
        Res b = login(OWNER2, "Brand2024x");
        pause();

        assertThat(delete("/api/users/me/sessions", a.json().path("accessToken").asText()).status()).isEqualTo(200);

        assertThat(get("/api/users/me", a.json().path("accessToken").asText()).errorCode()).isEqualTo("TOKEN_REVOKED");
        assertThat(get("/api/users/me", b.json().path("accessToken").asText()).errorCode()).isEqualTo("TOKEN_REVOKED");
        assertThat(post("/auth/refresh", null, map("refreshToken", b.json().path("refreshToken").asText())).status())
                .isEqualTo(401);
        assertThat(login(OWNER2, "Brand2024x").status()).isEqualTo(200);   // dang nhap lai binh thuong
    }
}
