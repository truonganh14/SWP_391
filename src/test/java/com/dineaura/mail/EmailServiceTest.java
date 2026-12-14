package com.dineaura.mail;

import com.dineaura.common.ApiException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** SPEC WF1: BR1-14 (SMTP loi -> EMAIL_SEND_FAILED 503), BR1-15 (khong co MAIL_HOST -> chi ghi log). */
class EmailServiceTest {
    @SuppressWarnings("unchecked")
    private final ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
    private final JavaMailSender sender = mock(JavaMailSender.class);

    private EmailService service(String host) {
        when(provider.getIfAvailable()).thenReturn(sender);
        when(provider.getObject()).thenReturn(sender);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        return new EmailService(provider, host, "DineAura <no-reply@dineaura.local>");
    }

    @Test
    void smtpFailureIsReportedAs503EmailSendFailed() {
        EmailService service = service("smtp.example.com");
        doThrow(new MailSendException("SMTP down")).when(sender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> service.sendOtp("owner@dineaura.vn", "xac thuc email", "123456", 10))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    org.assertj.core.api.Assertions.assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    org.assertj.core.api.Assertions.assertThat(e.getErrorCode()).isEqualTo("EMAIL_SEND_FAILED");
                });
    }

    @Test
    void sendsThroughSmtpWhenConfigured() {
        EmailService service = service("smtp.example.com");

        service.send("owner@dineaura.vn", "Hello", "<p>hi</p>");

        verify(sender).send(any(MimeMessage.class));
    }

    @Test
    void withoutMailHostOnlyLogsAndNeverTouchesSmtp() {
        EmailService service = new EmailService(provider, "", "DineAura <no-reply@dineaura.local>");

        assertThatCode(() -> service.sendOtp("owner@dineaura.vn", "xac thuc email", "123456", 10))
                .doesNotThrowAnyException();
        verifyNoInteractions(sender);
    }
}
