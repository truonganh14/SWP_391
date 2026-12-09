package com.dineaura.it;

import com.dineaura.util.VerificationLinks;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.Address;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Email di qua SMTP THAT (mot may chu SMTP gia mo cong that): moi OTP / link xac thuc / ma dat lai mat khau phai toi
 * dung hop thu cua email nguoi dung da dang ky - cai email ma ho cung dung de dang nhap - va dung duoc de hoan tat
 * thao tac. EmailService o day la ban that (khong mock).
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "app.auth.rate-limit.enabled=false",
        "spring.mail.host=127.0.0.1",
        "app.mail.google.client-id=",           // khong dung Gmail API o day, du may dev co bien GOOGLE_* nao
        "spring.mail.username=no-reply@dineaura.test",
        "spring.mail.password=unused",
        // GreenMail khong ho tro STARTTLS / AUTH
        "spring.mail.properties.mail.smtp.auth=false",
        "spring.mail.properties.mail.smtp.starttls.enable=false",
        "app.frontend-url=http://localhost:3000"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EmailDeliveryIntegrationTest {
    static final int SMTP_PORT = freePort();
    static final String PW = "Owner1Pass1";
    static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");
    static final Pattern LINK = Pattern.compile("http://localhost:3000/verify\\?token=(\\S+)");

    @RegisterExtension
    static final GreenMailExtension GREEN_MAIL =
            new GreenMailExtension(new ServerSetup(SMTP_PORT, "127.0.0.1", ServerSetup.PROTOCOL_SMTP))
                    // khoi dong 1 lan cho ca lop (truoc ca Spring) va nhan moi tai khoan, khong kiem tra mat khau
                    .withPerMethodLifecycle(false)
                    .withConfiguration(GreenMailConfiguration.aConfig().withDisabledAuthentication());

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.port", () -> SMTP_PORT);
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_email_delivery"));
    }

    @Autowired
    MockMvc mvc;
    final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void emptyMailboxes() throws Exception {
        GREEN_MAIL.purgeEmailFromAllMailboxes();
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private int call(String method, String path, Map<String, Object> body) throws Exception {
        return callFull(method, path, body).getResponse().getStatus();
    }

    private MvcResult callFull(String method, String path, Map<String, Object> body) throws Exception {
        var request = MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(method), path)
                .contentType(MediaType.APPLICATION_JSON);
        if (body != null) request.content(mapper.writeValueAsString(body));
        return mvc.perform(request).andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** Doi email (gui bat dong bo) toi va tra ve thu moi nhat. */
    private MimeMessage awaitMail(int expectedCount) {
        assertThat(GREEN_MAIL.waitForIncomingEmail(10_000, expectedCount))
                .as("email phai toi hop thu (SMTP that)").isTrue();
        MimeMessage[] all = GREEN_MAIL.getReceivedMessages();
        return all[all.length - 1];
    }

    private static String bodyOf(MimeMessage message) {
        return GreenMailUtil.getBody(message);
    }

    @Test
    void signupSendsTheOtpAndTheVerifyLinkToTheRegisteredAddressAndTheyWork() throws Exception {
        String email = "real.owner@x.com";
        assertThat(call("POST", "/auth/signup", Map.of("email", email, "password", PW))).isEqualTo(201);

        MimeMessage mail = awaitMail(1);
        assertThat(GREEN_MAIL.getReceivedMessages()).hasSize(1);
        // toi DUNG hop thu da dang ky, tu dia chi cau hinh
        assertThat(mail.getAllRecipients()).extracting(Address::toString).containsExactly(email);
        assertThat(((InternetAddress) mail.getFrom()[0]).getAddress()).isEqualTo("no-reply@dineaura.test");
        assertThat(mail.getSubject()).contains("OTP");

        String body = bodyOf(mail);
        Matcher code = CODE.matcher(body);
        assertThat(code.find()).as("co ma OTP 6 so trong email").isTrue();
        Matcher link = LINK.matcher(body);
        assertThat(link.find()).as("co link xac thuc trong email").isTrue();
        // link chua dung email + dung OTP in trong thu
        String[] decoded = VerificationLinks.decode(link.group(1));
        assertThat(decoded).containsExactly(email, code.group(1));

        // chua xac thuc thi chua dang nhap duoc
        assertThat(call("POST", "/auth/login", Map.of("email", email, "password", PW))).isEqualTo(403);
        // bam dung link trong email -> xac thuc xong, dang nhap duoc bang chinh email do
        assertThat(call("POST", "/auth/verify?token=" + link.group(1), null)).isEqualTo(200);
        assertThat(call("POST", "/auth/login", Map.of("email", email, "password", PW))).isEqualTo(200);
    }

    @Test
    void theOtpInTheEmailAloneAlsoVerifiesTheAccount() throws Exception {
        String email = "otp.only@x.com";
        call("POST", "/auth/signup", Map.of("email", email, "password", PW));

        String code = firstMatch(CODE, bodyOf(awaitMail(1)));

        assertThat(call("POST", "/auth/verify-email", Map.of("email", email, "otp", code))).isEqualTo(200);
        assertThat(call("POST", "/auth/login", Map.of("email", email, "password", PW))).isEqualTo(200);
    }

    @Test
    void resendGoesToTheSameAddressWithANewCode() throws Exception {
        String email = "resend.me@x.com";
        call("POST", "/auth/signup", Map.of("email", email, "password", PW));
        awaitMail(1);

        assertThat(call("POST", "/auth/resend-verify-email", Map.of("email", email))).isEqualTo(200);

        MimeMessage second = awaitMail(2);
        assertThat(second.getAllRecipients()).extracting(Address::toString).containsExactly(email);
        assertThat(LINK.matcher(bodyOf(second)).find()).isTrue();
    }

    @Test
    void forgotPasswordSendsAResetOtpOnlyToRegisteredAddressesAndItResetsThePassword() throws Exception {
        String email = "forgot.me@x.com";
        call("POST", "/auth/signup", Map.of("email", email, "password", PW));
        String verifyCode = firstMatch(CODE, bodyOf(awaitMail(1)));
        call("POST", "/auth/verify-email", Map.of("email", email, "otp", verifyCode));
        GREEN_MAIL.purgeEmailFromAllMailboxes();

        assertThat(call("POST", "/auth/forgot-password", Map.of("email", email))).isEqualTo(200);

        MimeMessage mail = awaitMail(1);
        assertThat(mail.getAllRecipients()).extracting(Address::toString).containsExactly(email);
        assertThat(mail.getSubject()).contains("OTP");
        String body = bodyOf(mail);
        // email dat lai mat khau khong kem link xac thuc
        assertThat(LINK.matcher(body).find()).isFalse();
        String resetCode = firstMatch(CODE, body);

        assertThat(call("POST", "/auth/reset-password",
                Map.of("email", email, "otp", resetCode, "newPassword", "Owner2Pass2"))).isEqualTo(200);
        assertThat(call("POST", "/auth/login", Map.of("email", email, "password", "Owner2Pass2"))).isEqualTo(200);
    }

    @Test
    void nothingIsSentToAddressesThatAreNotRegistered() throws Exception {
        // phan hoi giong het (khong lo tai khoan) nhung KHONG co email nao duoc gui toi dia chi la
        assertThat(call("POST", "/auth/forgot-password", Map.of("email", "stranger@x.com"))).isEqualTo(200);
        assertThat(call("POST", "/auth/resend-verify-email", Map.of("email", "stranger@x.com"))).isEqualTo(200);

        assertThat(GREEN_MAIL.waitForIncomingEmail(1_500, 1)).as("khong co email nao").isFalse();
        assertThat(GREEN_MAIL.getReceivedMessages()).isEmpty();
    }

    private static String firstMatch(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        assertThat(m.find()).as("khong thay %s trong email: %s", pattern, text).isTrue();
        return m.group(1);
    }
}
