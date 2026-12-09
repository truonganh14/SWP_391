package com.dineaura.it;

import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "Tiep tuc voi Google": toan bo luong phia backend (GET /auth/google/config, POST /auth/google) chay that voi mot may
 * chu Google gia: doi code, lay thong tin nguoi dung, tao / lien ket tai khoan, cap token dung duoc o cac API khac.
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "app.auth.rate-limit.enabled=false",
        "app.auth.google.client-id=google-client.apps.googleusercontent.com",
        "app.auth.google.client-secret=google-secret-value",
        "spring.mail.host=",
        "app.mail.google.client-id=",
        // Test nay kiem tra dang nhap Google, khong kiem tra email: khong co kenh email thi chi ghi OTP ra log
        "app.mail.allow-log-only=true"
})
@AutoConfigureMockMvc
class GoogleLoginIntegrationTest {
    static final FakeGoogle GOOGLE = new FakeGoogle();
    static final String REDIRECT = "http://localhost:3000/api/auth/google/callback";

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("app.auth.google.token-url", GOOGLE::tokenUrl);
        registry.add("app.auth.google.userinfo-url", GOOGLE::userinfoUrl);
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_google_login"));
    }

    @AfterAll
    static void stopGoogle() {
        GOOGLE.close();
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    UserRepository users;
    @Autowired
    PasswordEncoder encoder;
    final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void resetGoogle() {
        GOOGLE.codeRequests.clear();
        GOOGLE.userinfoRequests.clear();
        GOOGLE.codeStatus = 200;
        GOOGLE.codeResponse = null;
        GOOGLE.userinfoStatus = 200;
    }

    private MvcResult call(String method, String path, Object body, String bearer) throws Exception {
        var request = MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(method), path)
                .contentType(MediaType.APPLICATION_JSON);
        if (body != null) request.content(mapper.writeValueAsString(body));
        if (bearer != null) request.header("Authorization", "Bearer " + bearer);
        return mvc.perform(request).andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private MvcResult google() throws Exception {
        return call("POST", "/auth/google", Map.of("code", "auth-code-1", "redirectUri", REDIRECT), null);
    }

    private User createUser(String email, boolean verified, String status, String googleId) {
        User user = new User();
        user.setEmail(email);
        user.setPassword(encoder.encode("Owner1Pass1"));
        user.setName("Existing");
        user.setRole(Role.OWNER);
        user.setIsVerified(verified);
        user.setStatus(status);
        user.setGoogleId(googleId);
        return users.save(user);
    }

    @Test
    void configExposesOnlyTheEnabledFlagAndThePublicClientId() throws Exception {
        MvcResult result = call("GET", "/auth/google/config", null, null);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode data = json(result).path("data");
        assertThat(data.path("enabled").asBoolean()).isTrue();
        assertThat(data.path("clientId").asText()).isEqualTo("google-client.apps.googleusercontent.com");
        assertThat(result.getResponse().getContentAsString()).doesNotContain("google-secret-value");
    }

    @Test
    void theFirstGoogleLoginCreatesAVerifiedOwnerAndReturnsWorkingTokens() throws Exception {
        GOOGLE.signedInAs("sub-new-1", "New.Owner@Gmail.com", true, "Tran Thi B");

        MvcResult result = google();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        String accessToken = body.path("accessToken").asText();
        assertThat(accessToken).isNotBlank();
        assertThat(body.path("data").path("accessToken").asText()).isEqualTo(accessToken);
        assertThat(body.path("refreshToken").asText()).isNotBlank();
        JsonNode user = body.path("user");
        assertThat(user.path("email").asText()).isEqualTo("new.owner@gmail.com");   // chuan hoa chu thuong
        assertThat(user.path("role").asText()).isEqualTo("OWNER");
        assertThat(user.path("isVerified").asBoolean()).isTrue();
        assertThat(user.path("name").asText()).isEqualTo("Tran Thi B");
        assertThat(body.path("errorCode").asText()).as("chua co nha hang -> frontend sang trang tao nha hang")
                .isEqualTo("RESTAURANT_NOT_FOUND");
        assertThat(result.getResponse().getContentAsString()).doesNotContain("googleId").doesNotContain("password");

        User saved = users.findByEmailIgnoreCase("new.owner@gmail.com").orElseThrow();
        assertThat(saved.getGoogleId()).isEqualTo("sub-new-1");
        assertThat(saved.getPassword()).as("khong co mat khau").isNull();
        assertThat(saved.getAvatar()).startsWith("https://");

        // Backend da gui dung cac gia tri cho Google
        assertThat(GOOGLE.codeRequests).hasSize(1);
        assertThat(GOOGLE.codeRequests.get(0).form())
                .containsEntry("code", "auth-code-1")
                .containsEntry("client_id", "google-client.apps.googleusercontent.com")
                .containsEntry("client_secret", "google-secret-value")
                .containsEntry("redirect_uri", REDIRECT)
                .containsEntry("grant_type", "authorization_code");
        assertThat(GOOGLE.userinfoRequests.get(0).authorization()).startsWith("Bearer google-access-");

        // Token dung duoc o API khac, va refresh token xoay vong duoc
        MvcResult me = call("GET", "/api/users/me", null, accessToken);
        assertThat(me.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(me).toString()).contains("new.owner@gmail.com");
        assertThat(call("POST", "/auth/refresh", Map.of("refreshToken", body.path("refreshToken").asText()), null)
                .getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void theSecondGoogleLoginUsesTheSameAccount() throws Exception {
        GOOGLE.signedInAs("sub-repeat", "repeat@gmail.com", true, "Repeat");

        String firstId = json(google()).path("user").path("id").asText();
        String secondId = json(google()).path("user").path("id").asText();

        assertThat(secondId).isEqualTo(firstId);
        assertThat(users.findAll().stream().filter(u -> "repeat@gmail.com".equals(u.getEmail()))).hasSize(1);
    }

    @Test
    void googleSignsIntoAnExistingPasswordAccountAndTheOldPasswordStillWorks() throws Exception {
        User existing = createUser("both@gmail.com", true, User.STATUS_ACTIVE, null);
        GOOGLE.signedInAs("sub-both", "both@gmail.com", true, "Both Ways");

        JsonNode body = json(google());

        assertThat(body.path("user").path("id").asText()).isEqualTo(existing.getId());
        assertThat(users.findById(existing.getId()).orElseThrow().getGoogleId()).isEqualTo("sub-both");
        assertThat(call("POST", "/auth/login", Map.of("email", "both@gmail.com", "password", "Owner1Pass1"), null)
                .getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void anUnverifiedPreRegisteredAccountIsVerifiedByGoogleAndItsPasswordIsRemoved() throws Exception {
        // Ke gian dang ky san bang email cua nan nhan va dat mat khau cua ke gian
        assertThat(call("POST", "/auth/signup", Map.of("email", "victim@gmail.com", "password", "Attacker1Pass"), null)
                .getResponse().getStatus()).isEqualTo(201);
        assertThat(call("POST", "/auth/login", Map.of("email", "victim@gmail.com", "password", "Attacker1Pass"), null)
                .getResponse().getStatus()).as("chua xac thuc thi chua dang nhap duoc").isEqualTo(403);
        GOOGLE.signedInAs("sub-victim", "victim@gmail.com", true, "Victim");

        assertThat(google().getResponse().getStatus()).isEqualTo(200);

        User user = users.findByEmailIgnoreCase("victim@gmail.com").orElseThrow();
        assertThat(user.getIsVerified()).isTrue();
        assertThat(user.getPassword()).as("mat khau cua ke dang ky truoc phai bi xoa").isNull();
        MvcResult attacker = call("POST", "/auth/login",
                Map.of("email", "victim@gmail.com", "password", "Attacker1Pass"), null);
        assertThat(attacker.getResponse().getStatus()).isEqualTo(401);
        assertThat(json(attacker).path("errorCode").asText()).isEqualTo("INCORRECT_PASSWORD");
    }

    @Test
    void aBannedAccountCannotSignInWithGoogleAndIsLeftUntouched() throws Exception {
        User banned = createUser("banned@gmail.com", true, User.STATUS_BANNED, null);
        GOOGLE.signedInAs("sub-banned", "banned@gmail.com", true, "Banned");

        MvcResult result = google();

        assertThat(result.getResponse().getStatus()).isEqualTo(403);
        assertThat(json(result).path("errorCode").asText()).isEqualTo("ACCOUNT_BANNED");
        assertThat(users.findById(banned.getId()).orElseThrow().getGoogleId()).isNull();
    }

    @Test
    void aGoogleEmailThatGoogleHasNotVerifiedIsRejectedAndNothingIsCreated() throws Exception {
        GOOGLE.signedInAs("sub-unv", "unverified.google@gmail.com", false, "Unverified");

        MvcResult result = google();

        assertThat(result.getResponse().getStatus()).isEqualTo(403);
        assertThat(json(result).path("errorCode").asText()).isEqualTo("GOOGLE_EMAIL_NOT_VERIFIED");
        assertThat(users.findByEmailIgnoreCase("unverified.google@gmail.com")).isEmpty();
    }

    @Test
    void aDifferentGoogleAccountCannotTakeOverAnAccountLinkedToAnotherGoogleAccount() throws Exception {
        createUser("linked@gmail.com", true, User.STATUS_ACTIVE, "sub-original");
        GOOGLE.signedInAs("sub-other", "linked@gmail.com", true, "Other");

        MvcResult result = google();

        assertThat(result.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(result).path("errorCode").asText()).isEqualTo("GOOGLE_ACCOUNT_MISMATCH");
    }

    @Test
    void aTemporaryPasswordLockDoesNotBlockGoogleAndTheFailureCounterIsNotReset() throws Exception {
        User locked = createUser("locked@gmail.com", true, User.STATUS_ACTIVE, null);
        locked.setFailedLoginAttempts(7);
        locked.setLockedUntil(Instant.now().plus(10, ChronoUnit.MINUTES));
        users.save(locked);
        GOOGLE.signedInAs("sub-locked", "locked@gmail.com", true, "Locked");

        assertThat(google().getResponse().getStatus()).isEqualTo(200);

        User after = users.findById(locked.getId()).orElseThrow();
        assertThat(after.getFailedLoginAttempts()).isEqualTo(7);
        assertThat(after.getLockedUntil()).isNotNull();
        assertThat(call("POST", "/auth/login", Map.of("email", "locked@gmail.com", "password", "Owner1Pass1"), null)
                .getResponse().getStatus()).as("mat khau van bi khoa tam").isEqualTo(429);
    }

    @Test
    void googleRejectingTheCodeAsksTheUserToTryAgain() throws Exception {
        GOOGLE.codeStatus = 400;
        GOOGLE.codeResponse = "{\"error\":\"invalid_grant\",\"error_description\":\"Bad Request\"}";

        MvcResult result = google();

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        JsonNode body = json(result);
        assertThat(body.path("errorCode").asText()).isEqualTo("GOOGLE_CODE_INVALID");
        assertThat(body.path("googleError").asText()).isEqualTo("invalid_grant");
        assertThat(GOOGLE.userinfoRequests).isEmpty();
    }

    @Test
    void aWrongServerSideClientSecretIsAServerErrorNotTheUsersFault() throws Exception {
        GOOGLE.codeStatus = 401;
        GOOGLE.codeResponse = "{\"error\":\"invalid_client\",\"error_description\":\"Unauthorized\"}";

        MvcResult result = google();

        assertThat(result.getResponse().getStatus()).isEqualTo(502);
        assertThat(json(result).path("errorCode").asText()).isEqualTo("GOOGLE_CONFIG_INVALID");
        assertThat(result.getResponse().getContentAsString()).doesNotContain("google-secret-value");
    }

    @Test
    void googleBeingDownIsReportedAsBadGateway() throws Exception {
        GOOGLE.userinfoStatus = 500;

        MvcResult result = google();

        assertThat(result.getResponse().getStatus()).isEqualTo(502);
        assertThat(json(result).path("errorCode").asText()).isEqualTo("GOOGLE_UNAVAILABLE");
    }

    @Test
    void badInputIsRejectedBeforeGoogleIsCalled() throws Exception {
        MvcResult badUri = call("POST", "/auth/google", Map.of("code", "c", "redirectUri", "javascript:alert(1)"), null);
        MvcResult noCode = call("POST", "/auth/google", Map.of("redirectUri", REDIRECT), null);

        assertThat(badUri.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(badUri).path("errorCode").asText()).isEqualTo("INVALID_REDIRECT_URI");
        assertThat(noCode.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(noCode).path("errorCode").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(GOOGLE.codeRequests).isEmpty();
    }
}
