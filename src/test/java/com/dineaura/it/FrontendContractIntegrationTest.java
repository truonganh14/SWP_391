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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Frontend Next.js hien tai duoc viet theo hop dong cua backend Express cu. Test nay goi y het chuoi request ma
 * frontend gui (duong dan cu, dau "/" cuoi, token trong link email, oldPassword...) de dam bao dang ky -> xac thuc
 * -> dang nhap -> tao nha hang -> doi mat khau chay duoc tren giao dien that. Cac buoc phu thuoc nhau theo thu tu.
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "ADMIN_EMAIL=admin@dineaura.test",
        "ADMIN_PASSWORD=AdminPass123",
        "app.auth.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FrontendContractIntegrationTest extends ApiTestSupport {
    static final String OWNER = "fe.owner@x.com";
    static final String PW = "Owner1Pass1";
    static final String NEW_PW = "Owner2Pass2";

    String token;

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_frontend_contract"));
    }

    @Test
    @Order(1)
    void signupThenVerifyByEmailLinkLikeTheRegisterAndVerifyPages() throws Exception {
        // trang /register: chi gui email + password
        assertThat(post("/auth/signup", null, map("email", OWNER, "password", PW)).status()).isEqualTo(201);
        assertThat(login(OWNER, PW).errorCode()).isEqualTo("ACCOUNT_NOT_VERIFIED");

        // trang /verify?token=...: POST /auth/verify?token=... khong co body
        String otp = lastOtp(OWNER, OtpPurpose.VERIFY_EMAIL);
        Res missing = post("/auth/verify", null, null);
        assertThat(missing.status()).isEqualTo(400);
        assertThat(missing.errorCode()).isEqualTo("VERIFICATION_TOKEN_REQUIRED");
        assertThat(post("/auth/verify?token=khong-phai-token", null, null).errorCode())
                .isEqualTo("VERIFICATION_TOKEN_INVALID");
        Res wrong = post("/auth/verify?token=" + VerificationLinks.encode(OWNER, otherCode(otp)), null, null);
        assertThat(wrong.status()).isEqualTo(400);
        assertThat(wrong.errorCode()).isEqualTo("INVALID_OTP");

        String token = VerificationLinks.encode(OWNER, otp);
        assertThat(post("/auth/verify?token=" + token, null, null).status()).isEqualTo(200);
        // React StrictMode (dev) goi API 2 lan: lan 2 ngay sau do van phai bao thanh cong
        assertThat(post("/auth/verify?token=" + token, null, null).status()).isEqualTo(200);
    }

    @Test
    @Order(2)
    void resendVerifyEmailUsesTheLegacyPathAndAnswersTheSameForUnknownEmails() throws Exception {
        assertThat(post("/auth/signup", null, map("email", "fe.second@x.com", "password", PW)).status())
                .isEqualTo(201);
        int before = otpMailCount("fe.second@x.com");
        // signup da gui 1 email; "resend" bi chan 60s cua cung email nen lan dau xin lai cung phai qua throttle
        Res resend = post("/auth/resend-verify-email", null, map("email", "fe.second@x.com"));
        assertThat(resend.status()).isEqualTo(200);
        assertThat(otpMailCount("fe.second@x.com")).isEqualTo(before + 1);

        Res unknown = post("/auth/resend-verify-email", null, map("email", "nobody.here@x.com"));
        assertThat(unknown.status()).isEqualTo(200);
        assertThat(otpMailCount("nobody.here@x.com")).isZero();
    }

    @Test
    @Order(3)
    void loginTellsTheFrontendToCreateARestaurantWhenThereIsNone() throws Exception {
        Res res = login(OWNER, PW);

        assertThat(res.status()).isEqualTo(200);
        token = res.json().path("accessToken").asText();
        assertThat(token).isNotBlank();
        // frontend doc o cap ngoai cung: errorCode, restaurant, isFirstLogin
        assertThat(res.json().path("errorCode").asText()).isEqualTo("RESTAURANT_NOT_FOUND");
        assertThat(res.json().path("restaurant").isNull()).isTrue();
        assertThat(res.json().path("isFirstLogin").asBoolean()).isFalse();
        assertThat(res.json().path("user").path("email").asText()).isEqualTo(OWNER);
    }

    @Test
    @Order(4)
    void createRestaurantOnTheLegacyPathWithTrailingSlash() throws Exception {
        // create-restaurant-form.tsx: POST {api}/api/restaurants/  body {name}
        Res created = post("/api/restaurants/", token, map("name", "Bún Bò Huế Thái Anh"));

        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        // frontend: restaurant = result.restaurant ?? result.data ?? result; slug = restaurant.slug
        assertThat(created.data().path("slug").asText()).isEqualTo("bun-bo-hue-thai-anh");
        assertThat(created.data().path("id").asText()).isNotBlank();
        assertThat(created.data().path("name").asText()).isEqualTo("Bún Bò Huế Thái Anh");

        // tao lan 2: frontend coi 409 la "da co nha hang" roi chuyen vao dashboard
        Res again = post("/api/restaurants/", token, map("name", "Quan Khac"));
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.errorCode()).isEqualTo("RESTAURANT_EXISTS");
    }

    @Test
    @Order(5)
    void ownedRestaurantAndUpdateOnTheLegacyPaths() throws Exception {
        Res owned = get("/api/restaurants/owned", token);
        assertThat(owned.status()).isEqualTo(200);
        assertThat(owned.data().path("slug").asText()).isEqualTo("bun-bo-hue-thai-anh");
        assertThat(get("/api/restaurants/owned/", token).status()).isEqualTo(200);   // dau "/" cuoi

        Res updated = put("/api/restaurants/", token, map("name", "Bún Bò Huế Thái Anh 2", "taxRate", 8));
        assertThat(updated.status()).as(updated.toString()).isEqualTo(200);
        assertThat(updated.data().path("name").asText()).isEqualTo("Bún Bò Huế Thái Anh 2");

        // duong dan moi van dung duoc
        assertThat(get("/api/owner/restaurant", token).status()).isEqualTo(200);
    }

    @Test
    @Order(6)
    void nextLoginGoesStraightToTheDashboardSlug() throws Exception {
        Res res = login(OWNER, PW);

        assertThat(res.json().path("errorCode").isNull()).isTrue();
        assertThat(res.json().path("restaurant").path("slug").asText()).isNotBlank();
        assertThat(res.json().path("restaurant").path("id").asText()).isNotBlank();
        token = res.json().path("accessToken").asText();
    }

    @Test
    @Order(7)
    void superAdminHasNoRestaurantAndCannotCreateOne() throws Exception {
        Res admin = login("admin@dineaura.test", "AdminPass123");
        assertThat(admin.status()).isEqualTo(200);
        assertThat(admin.json().path("restaurant").isNull()).isTrue();
        String adminToken = admin.json().path("accessToken").asText();

        assertThat(post("/api/restaurants/", adminToken, map("name", "Admin Quan")).status()).isEqualTo(403);
        assertThat(get("/api/restaurants/owned", adminToken).status()).isEqualTo(403);
    }

    @Test
    @Order(8)
    void changePasswordLikeTheChangePasswordPageKeepsTheCurrentSession() throws Exception {
        // change-password-actions.ts: POST /auth/change-password {oldPassword, newPassword} + Bearer
        assertThat(post("/auth/change-password", null, map("oldPassword", PW, "newPassword", NEW_PW)).status())
                .isEqualTo(401);

        Res wrongOld = post("/auth/change-password", token, map("oldPassword", "SaiMatKhau1", "newPassword", NEW_PW));
        assertThat(wrongOld.status()).isEqualTo(400);
        assertThat(wrongOld.errorCode()).isEqualTo("INCORRECT_PASSWORD");

        Res ok = post("/auth/change-password", token, map("oldPassword", PW, "newPassword", NEW_PW));
        assertThat(ok.status()).as(ok.toString()).isEqualTo(200);

        // frontend van cam access token cu va goi /api/users/me ngay sau do -> khong duoc bi 401
        assertThat(get("/api/users/me", token).status()).isEqualTo(200);
        assertThat(get("/api/restaurants/owned", token).status()).isEqualTo(200);

        assertThat(login(OWNER, PW).errorCode()).isEqualTo("INCORRECT_PASSWORD");
        assertThat(login(OWNER, NEW_PW).status()).isEqualTo(200);
    }

    @Test
    @Order(9)
    void browserPreflightFromTheFrontendOriginIsAllowed() throws Exception {
        // create-restaurant-form.tsx la client component: trinh duyet goi thang backend nen co CORS preflight
        extraHeaders.put("Origin", "http://localhost:3000");
        extraHeaders.put("Access-Control-Request-Method", "POST");
        extraHeaders.put("Access-Control-Request-Headers", "authorization,content-type");

        Res res = call(org.springframework.http.HttpMethod.OPTIONS, "/api/restaurants/", null, null);

        assertThat(res.status()).isEqualTo(200);
        assertThat(res.header("Access-Control-Allow-Origin")).isEqualTo("http://localhost:3000");
        assertThat(res.header("Access-Control-Allow-Methods")).contains("POST");
        extraHeaders.clear();
    }
}
