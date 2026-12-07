package com.dineaura.service;

import com.dineaura.it.FakeGoogle;
import com.dineaura.service.GmailApiSender.GmailApiException;
import jakarta.mail.Message;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Gmail API gui thu that (qua may chu Google gia): doi refresh token, ma hoa thu, xu ly loi va goi y cach sua. */
class GmailApiSenderTest {
    static final String CLIENT_ID = "123-abc.apps.googleusercontent.com";
    static final String CLIENT_SECRET = "GOCSPX-a+b/c=d e";    // co ky tu dac biet: phai duoc URL-encode
    static final String REFRESH_TOKEN = "1//0gRefreshTokenValue";

    private final FakeGoogle google = new FakeGoogle();

    @AfterEach
    void stopGoogle() {
        google.close();
    }

    private GmailApiSender sender() {
        return new GmailApiSender(CLIENT_ID, CLIENT_SECRET, REFRESH_TOKEN, google.tokenUrl(), google.sendUrl());
    }

    @Test
    void exchangesTheRefreshTokenThenSendsTheMailToTheGivenAddress() throws Exception {
        sender().send("", "khach@x.com", "[DineAura] Ma OTP xac thuc tai khoan", "Ma OTP cua ban la: 123456");

        assertThat(google.tokenRequests).hasSize(1);
        assertThat(google.tokenRequests.get(0).form())
                .containsEntry("client_id", CLIENT_ID)
                .containsEntry("client_secret", CLIENT_SECRET)      // da URL-encode dung, giai ma ra nguyen ven
                .containsEntry("refresh_token", REFRESH_TOKEN)
                .containsEntry("grant_type", "refresh_token");

        assertThat(google.sendRequests).hasSize(1);
        FakeGoogle.Received sent = google.sendRequests.get(0);
        assertThat(sent.authorization()).isEqualTo("Bearer fake-access-1");
        assertThat(sent.contentType()).isEqualTo("application/json");
        MimeMessage mail = sent.mail();
        assertThat(mail.getRecipients(Message.RecipientType.TO)).hasSize(1);
        assertThat(((InternetAddress) mail.getRecipients(Message.RecipientType.TO)[0]).getAddress())
                .isEqualTo("khach@x.com");
        assertThat(mail.getFrom()).as("khong dat From: de Gmail dung tai khoan da cap quyen").isNull();
        assertThat(mail.getSubject()).isEqualTo("[DineAura] Ma OTP xac thuc tai khoan");
        assertThat((String) mail.getContent()).contains("Ma OTP cua ban la: 123456");
    }

    @Test
    void usesTheConfiguredFromAddress() throws Exception {
        sender().send(" no-reply@dineaura.vn ", "khach@x.com", "Hi", "body");

        MimeMessage mail = google.sendRequests.get(0).mail();
        assertThat(((InternetAddress) mail.getFrom()[0]).getAddress()).isEqualTo("no-reply@dineaura.vn");
    }

    @Test
    void vietnameseTextSurvivesTheMimeEncoding() throws Exception {
        sender().send("", "khach@x.com", "Mã OTP xác thực – DineAura", "Xin chào, mã của bạn là 654321.");

        MimeMessage mail = google.sendRequests.get(0).mail();
        assertThat(mail.getSubject()).isEqualTo("Mã OTP xác thực – DineAura");
        assertThat((String) mail.getContent()).isEqualTo("Xin chào, mã của bạn là 654321.");
    }

    @Test
    void reusesTheAccessTokenBetweenSends() {
        GmailApiSender sender = sender();

        sender.send("", "a@x.com", "1", "a");
        sender.send("", "b@x.com", "2", "b");

        assertThat(google.tokenRequests).as("chi doi refresh token mot lan").hasSize(1);
        assertThat(google.sendRequests).hasSize(2);
        assertThat(google.sendRequests.get(1).authorization()).isEqualTo("Bearer fake-access-1");
    }

    @Test
    void getsAFreshTokenAndRetriesOnceWhenGoogleRejectsTheOldOne() {
        GmailApiSender sender = sender();
        sender.send("", "a@x.com", "1", "a");
        google.reject401.set(1);

        sender.send("", "b@x.com", "2", "b");

        assertThat(google.tokenRequests).hasSize(2);
        assertThat(google.sendRequests).hasSize(3);
        assertThat(google.sendRequests.get(2).authorization()).isEqualTo("Bearer fake-access-2");
    }

    @Test
    void anExpiredRefreshTokenExplainsTheSevenDayLimitAndNeverLeaksSecrets() {
        google.tokenStatus = 400;
        google.tokenResponse = "{\"error\":\"invalid_grant\",\"error_description\":\"Token has been expired or revoked.\"}";

        assertThatThrownBy(() -> sender().send("", "a@x.com", "s", "b"))
                .isInstanceOf(GmailApiException.class)
                .hasMessageContaining("invalid_grant").hasMessageContaining("expired or revoked")
                .hasMessageNotContaining(REFRESH_TOKEN).hasMessageNotContaining(CLIENT_SECRET)
                .satisfies(e -> assertThat(((GmailApiException) e).hint())
                        .contains("GOOGLE_REFRESH_TOKEN").contains("Publish app").contains("7 ngay"));
        assertThat(google.sendRequests).as("khong co token thi khong gui").isEmpty();
    }

    @Test
    void aWrongClientSecretPointsAtTheClientSettings() {
        google.tokenStatus = 401;
        google.tokenResponse = "{\"error\":\"invalid_client\",\"error_description\":\"Unauthorized\"}";

        assertThatThrownBy(() -> sender().send("", "a@x.com", "s", "b"))
                .isInstanceOf(GmailApiException.class)
                .satisfies(e -> assertThat(((GmailApiException) e).hint())
                        .contains("GOOGLE_CLIENT_ID").contains("GOOGLE_CLIENT_SECRET"));
    }

    @Test
    void whenGmailApiIsNotEnabledTheHintSaysHowToTurnItOn() {
        google.sendStatus = 403;
        google.sendResponse = "{\"error\":{\"code\":403,\"message\":\"Gmail API has not been used in project 1 "
                + "before or it is disabled.\",\"status\":\"PERMISSION_DENIED\"}}";

        assertThatThrownBy(() -> sender().send("", "a@x.com", "s", "b"))
                .isInstanceOf(GmailApiException.class)
                .hasMessageContaining("403").hasMessageContaining("Gmail API has not been used")
                .satisfies(e -> assertThat(((GmailApiException) e).hint())
                        .contains("Library").contains("gmail.send"));
    }

    @Test
    void anUnreachableGoogleIsReportedAsAGmailApiExceptionNotARawIoException() {
        GmailApiSender sender = sender();
        google.close();

        assertThatThrownBy(() -> sender.send("", "a@x.com", "s", "b"))
                .isInstanceOf(GmailApiException.class)
                .hasMessageContaining("Khong ket noi duoc toi Google");
    }

    @Test
    void anInvalidRecipientIsRejectedBeforeAnythingIsSent() {
        assertThatThrownBy(() -> sender().send("", "not an email", "s", "b"))
                .isInstanceOf(GmailApiException.class);
        assertThat(google.sendRequests).isEmpty();
    }

    @Test
    void itNeedsAllThreeValuesToBeConfigured() {
        assertThat(new GmailApiSender("a", "b", "c", "", "").isConfigured()).isTrue();

        GmailApiSender partial = new GmailApiSender("a", "  ", "", "", "");
        assertThat(partial.isConfigured()).isFalse();
        assertThat(partial.isPartiallyConfigured()).isTrue();
        assertThat(partial.missing()).containsExactly("GOOGLE_CLIENT_SECRET", "GOOGLE_REFRESH_TOKEN");

        GmailApiSender none = new GmailApiSender("", null, "", "", "");
        assertThat(none.isConfigured()).isFalse();
        assertThat(none.isPartiallyConfigured()).as("chua dien gi: khong can canh bao thieu").isFalse();
        assertThat(none.missing()).hasSize(3);
    }

    @Test
    void verifyChecksTheCredentialsWithoutSendingAnyMail() {
        sender().verify();

        assertThat(google.tokenRequests).hasSize(1);
        assertThat(google.sendRequests).isEmpty();
    }

    @Test
    void verifyRejectsATokenThatCannotSendMail() {
        google.tokenResponse = "{\"access_token\":\"t\",\"expires_in\":3600,\"scope\":\"openid email\"}";

        assertThatThrownBy(() -> sender().verify())
                .isInstanceOf(GmailApiException.class)
                .hasMessageContaining("quyen gui thu")
                .satisfies(e -> assertThat(((GmailApiException) e).hint()).contains("gmail.send"));
    }

    @Test
    void verifyAcceptsATokenWhoseScopeIsNotReported() {
        google.tokenResponse = "{\"access_token\":\"t\",\"expires_in\":3600}";

        sender().verify();
    }

    @Test
    void verifyReportsABadRefreshToken() {
        google.tokenStatus = 400;
        google.tokenResponse = "{\"error\":\"invalid_grant\"}";

        assertThatThrownBy(() -> sender().verify()).isInstanceOf(GmailApiException.class);
    }
}
