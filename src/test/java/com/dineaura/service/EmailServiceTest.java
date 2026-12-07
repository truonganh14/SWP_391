package com.dineaura.service;

import com.dineaura.exception.ApiException;
import com.dineaura.model.enums.OtpPurpose;
import com.dineaura.model.enums.Role;
import com.dineaura.util.VerificationLinks;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailServiceTest {
    @SuppressWarnings("unchecked")
    private static ObjectProvider<JavaMailSender> provider(JavaMailSender sender) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        return provider;
    }

    @Test
    void emptySmtpHostMeansLogOnlyEvenIfSpringCreatedASender() {
        // spring.mail.host="${MAIL_HOST:}" van khien Spring Boot tao JavaMailSender; neu cu gui, SMTP loi se bi nuot
        // va OTP khong hien o dau ca. Host trong phai nghia la "chi ghi log".
        JavaMailSender sender = mock(JavaMailSender.class);
        EmailService service = new EmailService(provider(sender), null, "", "", "");

        service.send("a@x.com", "Hi", "body");

        verify(sender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void sendsThroughSmtpWhenConfigured() {
        JavaMailSender sender = mock(JavaMailSender.class);
        EmailService service = new EmailService(provider(sender), null, "noreply@dineaura.vn", "smtp.example.com", "");

        service.sendOtp("a@x.com", OtpPurpose.VERIFY_EMAIL, "123456", Duration.ofMinutes(5));

        var captor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertThat(message.getFrom()).isEqualTo("noreply@dineaura.vn");
        assertThat(message.getTo()).containsExactly("a@x.com");
        assertThat(message.getText()).contains("123456").contains("5 phut");
    }

    @Test
    void verifyEmailCarriesAClickableLinkThatDecodesBackToEmailAndOtp() {
        JavaMailSender sender = mock(JavaMailSender.class);
        EmailService service = new EmailService(provider(sender), null, "x@y.com", "smtp.example.com",
                "https://app.dineaura.vn/");   // dau "/" cuoi duoc bo de link khong bi "//"

        service.sendOtp("owner@x.com", OtpPurpose.VERIFY_EMAIL, "123456", Duration.ofMinutes(10));

        var captor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        String text = captor.getValue().getText();
        assertThat(text).contains("https://app.dineaura.vn/verify?token=").doesNotContain("vn//verify");
        String token = text.substring(text.indexOf("token=") + 6).lines().findFirst().orElseThrow();
        assertThat(VerificationLinks.decode(token)).containsExactly("owner@x.com", "123456");
    }

    @Test
    void resetPasswordEmailHasNoVerificationLink() {
        JavaMailSender sender = mock(JavaMailSender.class);
        EmailService service = new EmailService(provider(sender), null, "x@y.com", "smtp.example.com", "");

        service.sendOtp("a@x.com", OtpPurpose.RESET_PASSWORD, "654321", Duration.ofMinutes(10));

        var captor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        assertThat(captor.getValue().getText()).contains("654321").doesNotContain("/verify?token=");
    }

    @Test
    void smtpFailureNeverEscapesToTheCaller() {
        JavaMailSender sender = mock(JavaMailSender.class);
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("down"))
                .when(sender).send(any(SimpleMailMessage.class));
        EmailService service = new EmailService(provider(sender), null, "x@y.com", "smtp.example.com", "");

        service.sendStaffAccount("s@x.com", "Bep", "Quan A", Role.KDS, "Abc12345xyz9");   // khong nem loi

        verify(sender).send(any(SimpleMailMessage.class));
    }

    private static GmailApiSender gmail(boolean configured) {
        GmailApiSender gmail = mock(GmailApiSender.class);
        when(gmail.isConfigured()).thenReturn(configured);
        return gmail;
    }

    @Test
    void usesGmailApiInsteadOfSmtpWhenItIsConfigured() {
        JavaMailSender smtp = mock(JavaMailSender.class);
        GmailApiSender gmail = gmail(true);
        EmailService service = new EmailService(provider(smtp), gmail, "", "smtp.example.com", "");

        service.sendOtp("khach@x.com", OtpPurpose.VERIFY_EMAIL, "123456", Duration.ofMinutes(5));

        var body = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(gmail).send(eq(""), eq("khach@x.com"), contains("OTP"), body.capture());
        assertThat(body.getValue()).contains("123456");
        verifyNoInteractions(smtp);
    }

    @Test
    void gmailApiGetsTheConfiguredFromAddress() {
        GmailApiSender gmail = gmail(true);
        EmailService service = new EmailService(provider(null), gmail, " no-reply@dineaura.vn ", "", "");

        service.send("a@x.com", "Hi", "body");

        verify(gmail).send(eq("no-reply@dineaura.vn"), eq("a@x.com"), eq("Hi"), eq("body"));
    }

    @Test
    void gmailApiFailureNeverEscapesToTheCaller() {
        GmailApiSender gmail = gmail(true);
        org.mockito.Mockito.doThrow(new GmailApiSender.GmailApiException("403", "bat Gmail API"))
                .when(gmail).send(anyString(), anyString(), anyString(), anyString());
        EmailService service = new EmailService(provider(null), gmail, "", "", "");

        service.sendStaffAccount("s@x.com", "Bep", "Quan A", Role.KDS, "Abc12345xyz9");   // khong nem loi
        org.mockito.Mockito.doThrow(new IllegalStateException("boom"))
                .when(gmail).send(anyString(), anyString(), anyString(), anyString());
        service.send("a@x.com", "Hi", "body");

        verify(gmail, org.mockito.Mockito.times(2)).send(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void fallsBackToSmtpWhenGmailApiIsNotConfigured() {
        JavaMailSender smtp = mock(JavaMailSender.class);
        GmailApiSender gmail = gmail(false);
        EmailService service = new EmailService(provider(smtp), gmail, "x@y.com", "smtp.example.com", "");

        service.send("a@x.com", "Hi", "body");

        verify(smtp).send(any(SimpleMailMessage.class));
        verify(gmail, never()).send(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void noSenderBeanMeansLogOnly() {
        EmailService service = new EmailService(provider(null), null, "", "smtp.example.com", "");

        service.send("a@x.com", "Hi", "body");   // khong nem NullPointerException
    }

    // ---- sendOtpNow (dang ky / gui lai ma): that bai phai bao ra cho nguoi dung, khong duoc nuot ----

    private static void assertApiError(Throwable thrown, int status, String errorCode) {
        assertThat(thrown).isInstanceOf(ApiException.class);
        ApiException e = (ApiException) thrown;
        assertThat(e.getStatus().value()).isEqualTo(status);
        assertThat(e.getErrorCode()).isEqualTo(errorCode);
    }

    private static Throwable thrownBySendOtpNow(EmailService service) {
        return org.assertj.core.api.Assertions.catchThrowable(
                () -> service.sendOtpNow("a@x.com", OtpPurpose.VERIFY_EMAIL, "123456", Duration.ofMinutes(5)));
    }

    @Test
    void sendOtpNowDeliversThroughSmtpAndReturnsNormally() {
        JavaMailSender smtp = mock(JavaMailSender.class);
        EmailService service = new EmailService(provider(smtp), null, "x@y.com", "smtp.example.com", "");

        assertThat(thrownBySendOtpNow(service)).isNull();

        verify(smtp).send(any(SimpleMailMessage.class));
    }

    @Test
    void sendOtpNowReportsAGmailApiRejectionWithTheReasonAndHint() {
        GmailApiSender gmail = gmail(true);
        org.mockito.Mockito.doThrow(new GmailApiSender.GmailApiException(
                        "Google tu choi refresh token (400): invalid_grant", "Cap lai refresh token"))
                .when(gmail).send(anyString(), anyString(), anyString(), anyString());
        EmailService service = new EmailService(provider(null), gmail, "", "", "");

        Throwable thrown = thrownBySendOtpNow(service);

        assertApiError(thrown, 502, "EMAIL_SEND_FAILED");
        ApiException e = (ApiException) thrown;
        assertThat(e.getMessage()).contains("Gmail API");
        assertThat(e.getExtras()).containsEntry("reason", "Google tu choi refresh token (400): invalid_grant")
                .containsEntry("hint", "Cap lai refresh token");
    }

    @Test
    void sendOtpNowReportsAnUnexpectedGmailApiCrashToo() {
        GmailApiSender gmail = gmail(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("boom"))
                .when(gmail).send(anyString(), anyString(), anyString(), anyString());
        EmailService service = new EmailService(provider(null), gmail, "", "", "");

        Throwable thrown = thrownBySendOtpNow(service);

        assertApiError(thrown, 502, "EMAIL_SEND_FAILED");
        assertThat(((ApiException) thrown).getExtras().get("reason").toString()).contains("boom");
    }

    @Test
    void sendOtpNowReportsAnSmtpFailure() {
        JavaMailSender smtp = mock(JavaMailSender.class);
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailAuthenticationException("535 Username and Password not accepted"))
                .when(smtp).send(any(SimpleMailMessage.class));
        EmailService service = new EmailService(provider(smtp), null, "x@y.com", "smtp.example.com", "");

        Throwable thrown = thrownBySendOtpNow(service);

        assertApiError(thrown, 502, "EMAIL_SEND_FAILED");
        ApiException e = (ApiException) thrown;
        assertThat(e.getMessage()).contains("SMTP");
        assertThat(e.getExtras().get("reason").toString()).contains("535");
        assertThat(e.getExtras().get("hint").toString()).contains("MAIL_PASSWORD");
    }

    @Test
    void sendOtpNowSaysSmtpCredentialsAreEmptyInsteadOfAMysteriousConnectError() {
        var smtp = new org.springframework.mail.javamail.JavaMailSenderImpl();   // co host nhung chua co tai khoan / mat khau
        smtp.setHost("smtp.gmail.com");
        EmailService service = new EmailService(provider(smtp), null, "", "smtp.gmail.com", "");

        Throwable thrown = thrownBySendOtpNow(service);

        assertApiError(thrown, 502, "EMAIL_SEND_FAILED");
        ApiException e = (ApiException) thrown;
        assertThat(e.getExtras().get("reason").toString()).contains("MAIL_USERNAME va MAIL_PASSWORD").contains("trong");
        assertThat(e.getExtras().get("hint").toString()).contains("Ctrl+S");
        smtp.setUsername("owner@gmail.com");
        assertThat(EmailService.missingSmtpCredentials(smtp)).isEqualTo("MAIL_PASSWORD");
        smtp.setPassword("abcdefghijklmnop");
        assertThat(EmailService.missingSmtpCredentials(smtp)).isNull();
    }

    @Test
    void sendOtpNowRefusesWhenNoMailChannelIsConfigured() {
        EmailService service = new EmailService(provider(null), null, "", "", "");

        Throwable thrown = thrownBySendOtpNow(service);

        assertApiError(thrown, 503, "EMAIL_NOT_CONFIGURED");
        assertThat(((ApiException) thrown).getExtras()).containsKeys("reason", "hint");
    }

    @Test
    void theNotConfiguredErrorNamesTheMissingGoogleVariables() {
        GmailApiSender gmail = gmail(false);
        when(gmail.isPartiallyConfigured()).thenReturn(true);
        when(gmail.missing()).thenReturn(java.util.List.of("GOOGLE_REFRESH_TOKEN"));
        EmailService service = new EmailService(provider(null), gmail, "", "", "");

        Throwable thrown = thrownBySendOtpNow(service);

        assertApiError(thrown, 503, "EMAIL_NOT_CONFIGURED");
        assertThat(((ApiException) thrown).getExtras().get("reason").toString()).contains("GOOGLE_REFRESH_TOKEN");
    }

    @Test
    void sendOtpNowOnlyLogsWhenLogOnlyIsAllowed() {
        EmailService service = new EmailService(provider(null), null, "", "", "");
        service.allowLogOnly = true;

        assertThat(thrownBySendOtpNow(service)).isNull();
    }

    @Test
    void theAsyncOtpPathStillNeverThrows() {
        EmailService unconfigured = new EmailService(provider(null), null, "", "", "");
        unconfigured.sendOtp("a@x.com", OtpPurpose.RESET_PASSWORD, "123456", Duration.ofMinutes(5));   // chi ghi log

        GmailApiSender gmail = gmail(true);
        org.mockito.Mockito.doThrow(new GmailApiSender.GmailApiException("403", "bat Gmail API"))
                .when(gmail).send(anyString(), anyString(), anyString(), anyString());
        new EmailService(provider(null), gmail, "", "", "")
                .sendOtp("a@x.com", OtpPurpose.RESET_PASSWORD, "123456", Duration.ofMinutes(5));
    }
}
