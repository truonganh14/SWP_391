package com.dineaura.it;

import com.dineaura.model.Captcha;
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

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sai mat khau tu 5 lan tro len thi dang nhap phai kem captcha (GET /auth/captcha); khoa tam tai khoan chi con la lop
 * chan cuoi cung o lan sai thu 10. Cac buoc dung chung mot tai khoan nen phu thuoc nhau theo thu tu.
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "app.auth.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CaptchaLoginIntegrationTest extends ApiTestSupport {
    static final String EMAIL = "captcha.owner@x.com";
    static final String PW = "Owner1Pass1";

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_captcha"));
    }

    private void registerVerified(String email) throws Exception {
        assertThat(post("/auth/signup", null, map("email", email, "password", PW)).status()).isEqualTo(201);
        assertThat(post("/auth/verify-email", null,
                map("email", email, "otp", lastOtp(email, OtpPurpose.VERIFY_EMAIL))).status()).isEqualTo(200);
    }

    /** Lay mot captcha moi va tra ve {id, dap an dung} (dap an doc thang tu DB, khong the doan duoc tu anh). */
    private String[] newCaptcha() throws Exception {
        Res res = get("/auth/captcha", null);
        assertThat(res.status()).isEqualTo(200);
        String id = res.data().path("captchaId").asText();
        Captcha stored = mongo.findById(id, Captcha.class);
        assertThat(stored).as("captcha da luu").isNotNull();
        return new String[]{id, stored.getAnswer()};
    }

    private Res loginWithCaptcha(String password, String[] captcha) throws Exception {
        return post("/auth/login", null, map("email", EMAIL, "password", password,
                "captchaId", captcha[0], "captchaAnswer", captcha[1]));
    }

    private Res wrong() throws Exception {
        return login(EMAIL, "Sai1Matkhau");
    }

    private int failedAttempts() {
        return mongo.findOne(Query.query(Criteria.where("email").is(EMAIL)), User.class).getFailedLoginAttempts();
    }

    @Test
    @Order(1)
    void captchaEndpointReturnsAPngImageThatIsNotCached() throws Exception {
        Res res = get("/auth/captcha", null);

        assertThat(res.status()).isEqualTo(200);
        assertThat(res.header("Cache-Control")).contains("no-store");
        String image = res.data().path("image").asText();
        assertThat(image).startsWith("data:image/png;base64,");
        byte[] png = Base64.getDecoder().decode(image.substring("data:image/png;base64,".length()));
        assertThat(ImageIO.read(new ByteArrayInputStream(png))).isNotNull();
        assertThat(res.data().path("captchaId").asText()).isNotBlank();
        assertThat(res.data().path("expiresInSeconds").asLong()).isEqualTo(300);
        // moi lan mot ma khac nhau
        assertThat(get("/auth/captcha", null).data().path("captchaId").asText())
                .isNotEqualTo(res.data().path("captchaId").asText());
    }

    @Test
    @Order(2)
    void fourWrongPasswordsStillNeedNoCaptchaAndTheFifthAnnouncesIt() throws Exception {
        registerVerified(EMAIL);

        for (int i = 1; i <= 4; i++) {
            Res res = wrong();
            assertThat(res.status()).isEqualTo(401);
            assertThat(res.errorCode()).isEqualTo("INCORRECT_PASSWORD");
            assertThat(res.json().path("captchaRequired").asBoolean(true)).as("lan " + i).isFalse();
            assertThat(res.json().path("message").asText())
                    .contains("Con " + (5 - i) + " lan thu truoc khi phai nhap ma captcha");
        }

        Res fifth = wrong();
        assertThat(fifth.status()).isEqualTo(401);
        assertThat(fifth.errorCode()).isEqualTo("INCORRECT_PASSWORD");
        assertThat(fifth.json().path("captchaRequired").asBoolean()).isTrue();
        assertThat(fifth.json().path("message").asText()).contains("captcha");
    }

    @Test
    @Order(3)
    void afterFiveFailuresEvenTheRightPasswordIsRefusedWithoutACaptcha() throws Exception {
        Res none = login(EMAIL, PW);
        assertThat(none.status()).isEqualTo(400);
        assertThat(none.errorCode()).isEqualTo("CAPTCHA_REQUIRED");
        assertThat(none.json().path("captchaRequired").asBoolean()).isTrue();
        assertThat(none.json().path("accessToken").isMissingNode()).isTrue();

        String[] c = newCaptcha();
        Res blank = post("/auth/login", null, map("email", EMAIL, "password", PW,
                "captchaId", c[0], "captchaAnswer", "  "));
        assertThat(blank.errorCode()).isEqualTo("CAPTCHA_REQUIRED");

        // khong tinh la lan nhap sai mat khau: dem van la 5
        assertThat(failedAttempts()).isEqualTo(5);
    }

    @Test
    @Order(4)
    void aWrongOrUsedOrExpiredCaptchaIsRejectedAndNeverReusable() throws Exception {
        // dap an sai: captcha bi huy luon, khong cho thu lai tren cung mot anh
        String[] c1 = newCaptcha();
        Res wrongAnswer = post("/auth/login", null, map("email", EMAIL, "password", PW,
                "captchaId", c1[0], "captchaAnswer", otherCode(c1[1].substring(0, 5)).substring(0, 5)));
        assertThat(wrongAnswer.status()).isEqualTo(400);
        assertThat(wrongAnswer.errorCode()).isEqualTo("CAPTCHA_INVALID");
        assertThat(mongo.findById(c1[0], Captcha.class)).isNull();
        assertThat(loginWithCaptcha(PW, c1).errorCode()).as("dap an dung nhung anh da bi huy").isEqualTo("CAPTCHA_INVALID");

        // id khong ton tai
        assertThat(post("/auth/login", null, map("email", EMAIL, "password", PW,
                "captchaId", "khong-ton-tai", "captchaAnswer", "ABCDE")).errorCode()).isEqualTo("CAPTCHA_INVALID");

        // da dung mot lan (du sai mat khau) thi het gia tri
        String[] c2 = newCaptcha();
        Res wrongPw = loginWithCaptcha("Sai1Matkhau", c2);
        assertThat(wrongPw.status()).isEqualTo(401);
        assertThat(wrongPw.errorCode()).isEqualTo("INCORRECT_PASSWORD");
        assertThat(wrongPw.json().path("captchaRequired").asBoolean()).isTrue();
        assertThat(loginWithCaptcha(PW, c2).errorCode()).isEqualTo("CAPTCHA_INVALID");
        assertThat(failedAttempts()).as("sai mat khau van duoc tinh").isEqualTo(6);

        // het han
        String[] c3 = newCaptcha();
        mongo.updateFirst(Query.query(Criteria.where("_id").is(c3[0])),
                new Update().set("expiresAt", Instant.now().minusSeconds(5)), Captcha.class);
        assertThat(loginWithCaptcha(PW, c3).errorCode()).isEqualTo("CAPTCHA_INVALID");
    }

    @Test
    @Order(5)
    void theRightCaptchaWithTheRightPasswordLogsInAndClearsTheCounter() throws Exception {
        String[] c = newCaptcha();
        // dap an khong phan biet hoa thuong va khoang trang thua
        c[1] = " " + c[1].toLowerCase() + " ";
        Res ok = loginWithCaptcha(PW, c);

        assertThat(ok.status()).isEqualTo(200);
        assertThat(ok.json().path("accessToken").asText()).isNotBlank();
        assertThat(failedAttempts()).isZero();

        // het bat buoc captcha
        assertThat(login(EMAIL, PW).status()).isEqualTo(200);
        assertThat(wrong().json().path("message").asText()).contains("Con 4 lan thu truoc khi phai nhap ma captcha");
    }

    @Test
    @Order(6)
    void keepingOnFailingWithCaptchasEventuallyLocksTheAccountAndCaptchaStillAppliesAfterTheLock() throws Exception {
        // dang o 1 lan sai; them 4 lan -> 5 (bat dau can captcha)
        for (int i = 0; i < 4; i++) assertThat(wrong().status()).isEqualTo(401);
        assertThat(failedAttempts()).isEqualTo(5);

        // lan 6..9 sai (co captcha): con duoc thu, bao con may lan truoc khi bi khoa
        for (int expected = 6; expected <= 9; expected++) {
            Res res = loginWithCaptcha("Sai1Matkhau", newCaptcha());
            assertThat(res.status()).isEqualTo(401);
            assertThat(res.json().path("message").asText())
                    .contains("con " + (10 - expected) + " lan thu truoc khi tai khoan bi khoa tam");
            assertThat(failedAttempts()).isEqualTo(expected);
        }

        // lan sai thu 10 -> khoa tam
        Res locked = loginWithCaptcha("Sai1Matkhau", newCaptcha());
        assertThat(locked.status()).isEqualTo(429);
        assertThat(locked.errorCode()).isEqualTo("ACCOUNT_TEMPORARILY_LOCKED");
        assertThat(Long.parseLong(locked.header("Retry-After"))).isBetween(60L, 15 * 60L);
        // dang khoa: dung ca mat khau lan captcha cung bi chan
        assertThat(loginWithCaptcha(PW, newCaptcha()).status()).isEqualTo(429);

        // het han khoa: dem giu o moc captcha nen van phai giai captcha (khong duoc them dot thu khong captcha)
        assertThat(failedAttempts()).isEqualTo(5);
        mongo.updateFirst(Query.query(Criteria.where("email").is(EMAIL)),
                new Update().set("lockedUntil", Instant.now().minusSeconds(1)), User.class);
        assertThat(login(EMAIL, PW).errorCode()).isEqualTo("CAPTCHA_REQUIRED");
        assertThat(loginWithCaptcha(PW, newCaptcha()).status()).isEqualTo(200);
        assertThat(failedAttempts()).isZero();
    }

    @Test
    @Order(7)
    void unknownEmailsAndFreshAccountsNeverNeedACaptcha() throws Exception {
        Res unknown = login("khong.co.that@x.com", PW);
        assertThat(unknown.status()).isEqualTo(404);
        assertThat(unknown.errorCode()).isEqualTo("EMAIL_NOT_FOUND");

        registerVerified("captcha.fresh@x.com");
        assertThat(login("captcha.fresh@x.com", PW).status()).isEqualTo(200);
    }
}
