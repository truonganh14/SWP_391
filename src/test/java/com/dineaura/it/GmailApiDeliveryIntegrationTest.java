package com.dineaura.it;

import com.dineaura.util.VerificationLinks;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Message;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.Duration;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Gui email bang Gmail API (3 bien GOOGLE_*), toan bo luong that tu API toi hop thu: backend that + may chu Google gia.
 * Moi OTP / link xac thuc / ma dat lai mat khau phai gui toi DUNG email nguoi dung da dang ky va dung duoc.
 * SMTP bi bo trong de chung minh Gmail API la duong gui duy nhat.
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "app.auth.rate-limit.enabled=false",
        "spring.mail.host=",
        "app.mail.google.client-id=test-client.apps.googleusercontent.com",
        "app.mail.google.client-secret=test-secret",
        "app.mail.google.refresh-token=1//test-refresh-token",
        "app.mail.from=",
        "app.frontend-url=http://localhost:3000"
})
@AutoConfigureMockMvc
class GmailApiDeliveryIntegrationTest {
    static final FakeGoogle GOOGLE = new FakeGoogle();
    static final String PW = "Owner1Pass1";
    static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");
    static final Pattern LINK = Pattern.compile("http://localhost:3000/verify\\?token=(\\S+)");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("app.mail.google.token-url", GOOGLE::tokenUrl);
        registry.add("app.mail.google.send-url", GOOGLE::sendUrl);
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_gmail_api"));
    }

    @AfterAll
    static void stopGoogle() {
        GOOGLE.close();
    }

    @Autowired
    MockMvc mvc;
    final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void forgetEarlierRequests() {
        GOOGLE.sendRequests.clear();
    }

    private int call(String method, String path, Map<String, Object> body) throws Exception {
        var request = MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(method), path)
                .contentType(MediaType.APPLICATION_JSON);
        if (body != null) request.content(mapper.writeValueAsString(body));
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    /** Doi email (gui bat dong bo) toi Gmail API gia va tra ve thu thu {@code count}. */
    private MimeMessage awaitMail(int count) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(GOOGLE.sendRequests).as("email phai toi Gmail API").hasSizeGreaterThanOrEqualTo(count));
        return GOOGLE.sendRequests.get(count - 1).mail();
    }

    private static String recipient(MimeMessage mail) throws Exception {
        assertThat(mail.getRecipients(Message.RecipientType.TO)).hasSize(1);
        return ((InternetAddress) mail.getRecipients(Message.RecipientType.TO)[0]).getAddress();
    }

    private static String firstMatch(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        assertThat(m.find()).as("khong thay %s trong email: %s", pattern, text).isTrue();
        return m.group(1);
    }

    @Test
    void signupSendsTheOtpAndTheLinkThroughGmailApiToTheRegisteredAddressAndTheyWork() throws Exception {
        String email = "gmail.owner@x.com";
        assertThat(call("POST", "/auth/signup", Map.of("email", email, "password", PW))).isEqualTo(201);

        MimeMessage mail = awaitMail(1);
        assertThat(recipient(mail)).isEqualTo(email);
        assertThat(mail.getSubject()).contains("OTP");
        assertThat(GOOGLE.sendRequests.get(0).authorization()).startsWith("Bearer fake-access-");
        // Backend da dung dung 3 gia tri GOOGLE_* de doi token
        assertThat(GOOGLE.tokenRequests.get(0).form())
                .containsEntry("client_id", "test-client.apps.googleusercontent.com")
                .containsEntry("client_secret", "test-secret")
                .containsEntry("refresh_token", "1//test-refresh-token");

        String body = (String) mail.getContent();
        String code = firstMatch(CODE, body);
        String[] decoded = VerificationLinks.decode(firstMatch(LINK, body));
        assertThat(decoded).containsExactly(email, code);

        assertThat(call("POST", "/auth/login", Map.of("email", email, "password", PW))).isEqualTo(403);
        assertThat(call("POST", "/auth/verify?token=" + firstMatch(LINK, body), null)).isEqualTo(200);
        assertThat(call("POST", "/auth/login", Map.of("email", email, "password", PW))).isEqualTo(200);
    }

    @Test
    void forgotPasswordSendsAResetOtpThroughGmailApiAndItResetsThePassword() throws Exception {
        String email = "gmail.forgot@x.com";
        call("POST", "/auth/signup", Map.of("email", email, "password", PW));
        String verifyCode = firstMatch(CODE, (String) awaitMail(1).getContent());
        call("POST", "/auth/verify-email", Map.of("email", email, "otp", verifyCode));
        GOOGLE.sendRequests.clear();

        assertThat(call("POST", "/auth/forgot-password", Map.of("email", email))).isEqualTo(200);

        MimeMessage mail = awaitMail(1);
        assertThat(recipient(mail)).isEqualTo(email);
        String body = (String) mail.getContent();
        assertThat(LINK.matcher(body).find()).as("email dat lai mat khau khong kem link xac thuc").isFalse();
        assertThat(call("POST", "/auth/reset-password",
                Map.of("email", email, "otp", firstMatch(CODE, body), "newPassword", "Owner2Pass2"))).isEqualTo(200);
        assertThat(call("POST", "/auth/login", Map.of("email", email, "password", "Owner2Pass2"))).isEqualTo(200);
    }

    @Test
    void nothingIsSentToUnregisteredAddresses() throws Exception {
        assertThat(call("POST", "/auth/forgot-password", Map.of("email", "stranger@x.com"))).isEqualTo(200);
        assertThat(call("POST", "/auth/resend-verify-email", Map.of("email", "stranger@x.com"))).isEqualTo(200);

        Thread.sleep(1_500);   // email gui bat dong bo: cho du lau de neu co gui thi da toi
        assertThat(GOOGLE.sendRequests).isEmpty();
    }

    /** Nhu {@link #call} nhung tra ve ca thong tin trong body loi (errorCode, reason, hint). */
    private com.fasterxml.jackson.databind.JsonNode callJson(String path, Map<String, Object> body) throws Exception {
        var response = mvc.perform(MockMvcRequestBuilders.post(path).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body))).andReturn().getResponse();
        return mapper.createObjectNode().put("httpStatus", response.getStatus())
                .setAll((com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(response.getContentAsString()));
    }

    @Test
    void aGoogleOutageIsReportedToTheUserWithTheReasonAndLeavesNoHalfCreatedAccount() throws Exception {
        String email = "outage@x.com";
        GOOGLE.sendStatus = 500;
        try {
            var res = callJson("/auth/signup", Map.of("email", email, "password", PW));

            assertThat(res.path("httpStatus").asInt()).as(res.toString()).isEqualTo(502);
            assertThat(res.path("errorCode").asText()).isEqualTo("EMAIL_SEND_FAILED");
            assertThat(res.path("message").asText()).contains("Gmail API");
            assertThat(res.path("reason").asText()).as("ly do that tu Google").contains("500");
            assertThat(res.path("hint").asText()).isNotBlank();
            assertThat(GOOGLE.sendRequests).as("backend da that su thu gui").hasSize(1);
            // khong de lai tai khoan treo
            assertThat(callJson("/auth/login", Map.of("email", email, "password", PW)).path("errorCode").asText())
                    .isEqualTo("EMAIL_NOT_FOUND");
        } finally {
            GOOGLE.sendStatus = 200;
        }

        // Google het loi -> dang ky lai cung email chay binh thuong va ma toi hop thu
        assertThat(call("POST", "/auth/signup", Map.of("email", email, "password", PW))).isEqualTo(201);
        assertThat(recipient(awaitMail(2))).isEqualTo(email);
    }

    @Test
    void aGoogleRejectionOnResendIsReportedButAGoogleOutageNeverLeaksWhoIsRegisteredViaForgotPassword() throws Exception {
        String email = "resend.outage@x.com";
        assertThat(call("POST", "/auth/signup", Map.of("email", email, "password", PW))).isEqualTo(201);
        GOOGLE.sendStatus = 403;
        GOOGLE.sendResponse = "{\"error\":{\"code\":403,\"message\":\"Gmail API has not been used in project 1 before or it is disabled.\"}}";
        try {
            var resend = callJson("/auth/resend-verify-email", Map.of("email", email));
            assertThat(resend.path("httpStatus").asInt()).isEqualTo(502);
            assertThat(resend.path("errorCode").asText()).isEqualTo("EMAIL_SEND_FAILED");
            assertThat(resend.path("reason").asText()).contains("403");

            // quen mat khau giu nguyen cau tra loi chung (200) cho moi dia chi du Google dang loi
            assertThat(call("POST", "/auth/forgot-password", Map.of("email", email))).isEqualTo(200);
            assertThat(call("POST", "/auth/forgot-password", Map.of("email", "ghost.outage@x.com"))).isEqualTo(200);
        } finally {
            GOOGLE.sendStatus = 200;
            GOOGLE.sendResponse = "{\"id\":\"msg-1\",\"labelIds\":[\"SENT\"]}";
        }
    }
}
