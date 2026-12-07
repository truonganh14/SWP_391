package com.dineaura.it;

import com.dineaura.model.Captcha;
import com.dineaura.model.User;
import com.dineaura.model.enums.OtpPurpose;
import com.dineaura.model.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hanh trinh quen mat khau / dat lai / doi mat khau chay tron ven, gom ca cac tinh huong "kho": dang bi doi captcha hoac
 * khoa tam ma quen mat khau, tai khoan chua xac thuc, tai khoan Google khong co mat khau, nhan vien doi mat khau tam.
 * Dung cau hinh mac dinh that (captcha tu lan sai thu 5, khoa tu lan thu 10).
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "app.auth.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
class PasswordRecoveryJourneyIntegrationTest extends ApiTestSupport {
    static final String PW = "Owner1Pass1";
    static final String NEW_PW = "Owner2Pass2";

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_pw_journey"));
    }

    @Autowired
    PasswordEncoder encoder;

    private void registerVerified(String email) throws Exception {
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        assertThat(post("/auth/verify-email", null,
                map("email", email, "otp", lastOtp(email, OtpPurpose.VERIFY_EMAIL))).status()).isEqualTo(200);
    }

    private User user(String email) {
        return mongo.findOne(Query.query(Criteria.where("email").is(email)), User.class);
    }

    private User createUser(String email, String rawPassword, Role role, boolean firstLogin, String status) {
        User user = new User();
        user.setEmail(email);
        user.setPassword(rawPassword == null ? null : encoder.encode(rawPassword));
        user.setName("Test");
        user.setRole(role);
        user.setIsVerified(true);
        user.setIsFirstLogin(firstLogin);
        user.setStatus(status);
        return mongo.save(user);
    }

    private String[] newCaptcha() throws Exception {
        String id = get("/auth/captcha", null).data().path("captchaId").asText();
        return new String[]{id, mongo.findById(id, Captcha.class).getAnswer()};
    }

    /** Sai mat khau {@code count} lan, tu lan thu 6 tro di kem captcha dung nhu giao dien se lam. */
    private void wrongPasswords(String email, int count) throws Exception {
        for (int i = 1; i <= count; i++) {
            Res res;
            if (i <= 5) {
                res = login(email, "Sai1Matkhau");
            } else {
                String[] captcha = newCaptcha();
                res = post("/auth/login", null, map("email", email, "password", "Sai1Matkhau",
                        "captchaId", captcha[0], "captchaAnswer", captcha[1]));
            }
            assertThat(res.status()).as("lan sai thu %d: %s", i, res).isIn(401, 429);
        }
    }

    private void resetPassword(String email, String newPassword) throws Exception {
        assertThat(post("/auth/forgot-password", null, map("email", email)).status()).isEqualTo(200);
        String otp = lastOtp(email, OtpPurpose.RESET_PASSWORD);
        assertThat(otp).as("OTP dat lai mat khau da duoc gui toi " + email).isNotNull();
        Res res = post("/auth/reset-password", null, map("email", email, "otp", otp, "newPassword", newPassword));
        assertThat(res.status()).as(res.toString()).isEqualTo(200);
    }

    @Test
    void forgettingThePasswordWhileCaptchaIsRequiredClearsTheCaptchaAfterTheReset() throws Exception {
        String email = "needs.captcha@x.com";
        registerVerified(email);
        wrongPasswords(email, 5);
        // dang bi doi captcha: dung mat khau ma thieu captcha van bi tu choi
        assertThat(login(email, PW).errorCode()).isEqualTo("CAPTCHA_REQUIRED");

        resetPassword(email, NEW_PW);

        Res ok = login(email, NEW_PW);
        assertThat(ok.status()).as("sau khi dat lai mat khau dang nhap duoc ngay, khong can captcha: " + ok).isEqualTo(200);
        assertThat(user(email).getFailedLoginAttempts()).isZero();
        Res old = login(email, PW);
        assertThat(old.errorCode()).isEqualTo("INCORRECT_PASSWORD");
        assertThat(old.json().path("captchaRequired").asBoolean()).isFalse();
    }

    @Test
    void forgettingThePasswordWhileLockedUnlocksTheAccountRightAway() throws Exception {
        String email = "locked.forgot@x.com";
        registerVerified(email);
        wrongPasswords(email, 10);
        assertThat(login(email, PW).status()).as("dang bi khoa tam").isEqualTo(429);

        resetPassword(email, NEW_PW);

        assertThat(login(email, NEW_PW).status()).isEqualTo(200);
        assertThat(user(email).getLockedUntil()).isNull();
    }

    @Test
    void anUnverifiedAccountThatForgetsItsPasswordIsVerifiedByTheResetAndCanLogIn() throws Exception {
        String email = "never.verified@x.com";
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        assertThat(login(email, PW).errorCode()).isEqualTo("ACCOUNT_NOT_VERIFIED");

        resetPassword(email, NEW_PW);

        assertThat(login(email, NEW_PW).status()).isEqualTo(200);
        assertThat(user(email).getIsVerified()).isTrue();
    }

    @Test
    void noResetMailGoesToStrangersOrBannedAccountsAndTheAnswerIsTheSame() throws Exception {
        createUser("banned.forgot@x.com", PW, Role.OWNER, false, User.STATUS_BANNED);

        Res stranger = post("/auth/forgot-password", null, map("email", "stranger.forgot@x.com"));
        Res banned = post("/auth/forgot-password", null, map("email", "banned.forgot@x.com"));

        assertThat(stranger.status()).isEqualTo(200);
        assertThat(banned.status()).isEqualTo(200);
        assertThat(banned.json().path("message").asText()).isEqualTo(stranger.json().path("message").asText());
        assertThat(otpMailCount("stranger.forgot@x.com")).isZero();
        assertThat(otpMailCount("banned.forgot@x.com")).isZero();
    }

    @Test
    void aWeakNewPasswordIsRejectedWithoutBurningTheOtp() throws Exception {
        String email = "weak.reset@x.com";
        registerVerified(email);
        post("/auth/forgot-password", null, map("email", email));
        String otp = lastOtp(email, OtpPurpose.RESET_PASSWORD);

        Res weak = post("/auth/reset-password", null, map("email", email, "otp", otp, "newPassword", "onlyletters"));
        Res tooLong = post("/auth/reset-password", null,
                map("email", email, "otp", otp, "newPassword", "A1" + "x".repeat(80)));

        assertThat(weak.status()).isEqualTo(400);
        assertThat(weak.errorCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(tooLong.status()).isEqualTo(400);
        // cung ma OTP do van dung duoc cho mat khau hop le
        assertThat(post("/auth/reset-password", null, map("email", email, "otp", otp, "newPassword", NEW_PW))
                .status()).isEqualTo(200);
    }

    @Test
    void onlyTheNewestResetOtpWorksAndAVerificationOtpCannotResetAPassword() throws Exception {
        String email = "otp.rules@x.com";
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        String verifyOtp = lastOtp(email, OtpPurpose.VERIFY_EMAIL);

        // OTP xac thuc email khong dung de dat lai mat khau
        post("/auth/forgot-password", null, map("email", email));
        String first = lastOtp(email, OtpPurpose.RESET_PASSWORD);
        Res cross = post("/auth/reset-password", null, map("email", email, "otp", verifyOtp, "newPassword", NEW_PW));
        if (!verifyOtp.equals(first)) {
            assertThat(cross.errorCode()).isEqualTo("INVALID_OTP");
        }

        // xin ma moi thi ma cu het hieu luc
        post("/auth/forgot-password", null, map("email", email));
        String second = lastOtp(email, OtpPurpose.RESET_PASSWORD);
        if (!second.equals(first)) {
            assertThat(post("/auth/reset-password", null, map("email", email, "otp", first, "newPassword", NEW_PW))
                    .errorCode()).isEqualTo("INVALID_OTP");
        }
        assertThat(post("/auth/reset-password", null, map("email", email, "otp", second, "newPassword", NEW_PW))
                .status()).isEqualTo(200);
        // ma da dung mot lan thi het gia tri
        assertThat(post("/auth/reset-password", null, map("email", email, "otp", second, "newPassword", "Owner3Pass3"))
                .status()).isEqualTo(400);
    }

    @Test
    void anAccountWithoutAPasswordNeverCausesAServerErrorAndCanSetOneByForgotPassword() throws Exception {
        String email = "google.only@x.com";
        User noPassword = createUser(email, null, Role.OWNER, false, User.STATUS_ACTIVE);

        Res login = login(email, PW);
        assertThat(login.status()).as(login.toString()).isEqualTo(401);
        assertThat(login.errorCode()).isEqualTo("INCORRECT_PASSWORD");

        // da dang nhap bang Google (co token) nhung chua co mat khau de nhap vao "mat khau hien tai"
        String token = jwtFor(noPassword);
        Res change = post("/auth/change-password", token, map("oldPassword", PW, "newPassword", NEW_PW));
        assertThat(change.status()).as(change.toString()).isEqualTo(400);
        assertThat(change.errorCode()).isEqualTo("INCORRECT_PASSWORD");

        resetPassword(email, NEW_PW);

        assertThat(login(email, NEW_PW).status()).isEqualTo(200);
    }

    @Test
    void aStaffMemberMustReplaceTheTemporaryPasswordAndThenIsFree() throws Exception {
        String email = "staff.first@x.com";
        createUser(email, "Temp1Pass9x", Role.STAFF, true, User.STATUS_ACTIVE);

        Res first = login(email, "Temp1Pass9x");
        assertThat(first.status()).isEqualTo(200);
        assertThat(first.json().path("isFirstLogin").asBoolean()).isTrue();
        String token = first.json().path("accessToken").asText();

        // ten truong cu cua frontend (oldPassword) va ten moi (currentPassword) deu duoc nhan
        Res same = post("/auth/change-password", token, map("oldPassword", "Temp1Pass9x", "newPassword", "Temp1Pass9x"));
        assertThat(same.errorCode()).isEqualTo("SAME_PASSWORD");
        Res changed = post("/auth/change-password", token, map("oldPassword", "Temp1Pass9x", "newPassword", NEW_PW));
        assertThat(changed.status()).as(changed.toString()).isEqualTo(200);
        assertThat(changed.json().path("accessToken").asText()).isNotBlank();

        // phien hien tai van dung duoc ngay sau khi doi (frontend lay lai thong tin user bang token cu)
        Res me = get("/api/users/me", token);
        assertThat(me.status()).as(me.toString()).isEqualTo(200);
        assertThat(me.json().toString()).contains(email);
        assertThat(user(email).getIsFirstLogin()).isFalse();

        assertThat(login(email, "Temp1Pass9x").errorCode()).isEqualTo("INCORRECT_PASSWORD");
        Res again = login(email, NEW_PW);
        assertThat(again.status()).isEqualTo(200);
        assertThat(again.json().path("isFirstLogin").asBoolean()).isFalse();
    }

    @Test
    void changePasswordRejectsBadInputWithClearCodes() throws Exception {
        String email = "change.rules@x.com";
        registerVerified(email);
        String token = accessToken(email, PW);

        assertThat(post("/auth/change-password", null, map("oldPassword", PW, "newPassword", NEW_PW)).status())
                .as("khong co token").isEqualTo(401);
        assertThat(post("/auth/change-password", token, map("oldPassword", "Sai1Matkhau", "newPassword", NEW_PW))
                .errorCode()).isEqualTo("INCORRECT_PASSWORD");
        assertThat(post("/auth/change-password", token, map("oldPassword", PW, "newPassword", "abcdefgh"))
                .errorCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(post("/auth/change-password", token, map("oldPassword", PW)).status()).as("thieu newPassword")
                .isEqualTo(400);
        assertThat(post("/auth/change-password", token, map("newPassword", NEW_PW)).status())
                .as("thieu mat khau hien tai").isEqualTo(400);

        assertThat(post("/auth/change-password", token, map("oldPassword", PW, "newPassword", NEW_PW)).status())
                .isEqualTo(200);
        assertThat(login(email, NEW_PW).status()).isEqualTo(200);
        assertThat(login(email, PW).status()).isEqualTo(401);
    }

    @Test
    void repeatedWrongCurrentPasswordsInChangePasswordLockTheAccountLikeLoginDoes() throws Exception {
        String email = "change.bruteforce@x.com";
        registerVerified(email);
        String token = accessToken(email, PW);

        for (int i = 0; i < 10; i++) {
            Res res = post("/auth/change-password", token, map("oldPassword", "Sai1Matkhau", "newPassword", NEW_PW));
            assertThat(res.status()).as("lan %d: %s", i + 1, res).isIn(400, 429);
        }

        Res locked = post("/auth/change-password", token, map("oldPassword", PW, "newPassword", NEW_PW));
        assertThat(locked.status()).as("khoa tam ngay ca khi lan nay dung mat khau: " + locked).isEqualTo(429);
        assertThat(locked.errorCode()).isEqualTo("ACCOUNT_TEMPORARILY_LOCKED");
        assertThat(locked.header("Retry-After")).isNotBlank();
        assertThat(login(email, PW).status()).isEqualTo(429);
    }

    @Test
    void afterChangingThePasswordTheOldRefreshTokenIsDeadTheNewOneWorksAndLogoutNeverFails() throws Exception {
        String email = "change.refresh@x.com";
        registerVerified(email);
        Res first = login(email, PW);
        String access = first.json().path("accessToken").asText();
        String oldRefresh = first.json().path("refreshToken").asText();
        assertThat(oldRefresh).isNotBlank();

        Res changed = post("/auth/change-password", access, map("oldPassword", PW, "newPassword", NEW_PW));
        assertThat(changed.status()).as(changed.toString()).isEqualTo(200);
        String newRefresh = changed.json().path("refreshToken").asText();
        assertThat(newRefresh).isNotBlank().isNotEqualTo(oldRefresh);

        // frontend hien tai chi giu refresh token cu trong cookie: dang xuat luc nay van phai thanh cong (khong 5xx)
        assertThat(post("/auth/logout", null, map("refreshToken", oldRefresh)).status()).isLessThan(500);
        assertThat(post("/auth/refresh", null, map("refreshToken", oldRefresh)).status()).isEqualTo(401);

        Res refreshed = post("/auth/refresh", null, map("refreshToken", newRefresh));
        assertThat(refreshed.status()).as(refreshed.toString()).isEqualTo(200);
        assertThat(refreshed.json().path("accessToken").asText()).isNotBlank();
        // access token dang dung van chay (frontend lay lai thong tin user bang token nay ngay sau khi doi mat khau)
        assertThat(get("/api/users/me", access).status()).isEqualTo(200);
    }

    private String jwtFor(User user) {
        return jwtService.accessToken(user);
    }

    @Autowired
    com.dineaura.service.JwtService jwtService;
}
