package com.dineaura.config;

import com.dineaura.service.GmailApiSender;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MailStartupCheckTest {
    @SuppressWarnings("unchecked")
    private final ObjectProvider<org.springframework.mail.javamail.JavaMailSender> provider = mock(ObjectProvider.class);
    private final JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);

    private MailStartupCheck check(String host) {
        when(provider.getIfAvailable()).thenReturn(sender);
        when(sender.getUsername()).thenReturn("owner@gmail.com");
        when(sender.getPassword()).thenReturn("abcdefghijklmnop");
        return new MailStartupCheck(provider, null, host, "587", "no-reply@x.com");
    }

    @Test
    void withoutAHostItOnlyWarnsAndNeverOpensAConnection() throws Exception {
        check("  ").check();

        verify(sender, never()).testConnection();
    }

    @Test
    void withAHostItTestsTheConnection() throws Exception {
        check("smtp.gmail.com").check();

        verify(sender).testConnection();
    }

    @Test
    void blankSmtpCredentialsAreReportedAsEmptyInsteadOfTryingToConnect() throws Exception {
        MailStartupCheck check = check("smtp.gmail.com");
        when(sender.getUsername()).thenReturn("");
        when(sender.getPassword()).thenReturn(null);

        check.check();

        verify(sender, never()).testConnection();
    }

    @Test
    void aFailingSmtpNeverBreaksStartup() throws Exception {
        doThrow(new AuthenticationFailedException("535 bad credentials")).when(sender).testConnection();
        MailStartupCheck check = check("smtp.gmail.com");

        assertThatCode(check::check).doesNotThrowAnyException();
        doThrow(new IllegalStateException("boom")).when(sender).testConnection();
        assertThatCode(check::check).doesNotThrowAnyException();
    }

    private MailStartupCheck checkWith(GmailApiSender gmail, String host) {
        when(provider.getIfAvailable()).thenReturn(sender);
        when(sender.getUsername()).thenReturn("owner@gmail.com");
        when(sender.getPassword()).thenReturn("abcdefghijklmnop");
        return new MailStartupCheck(provider, gmail, host, "587", "");
    }

    @Test
    void gmailApiIsVerifiedInsteadOfSmtpWhenAllThreeValuesAreSet() throws Exception {
        GmailApiSender gmail = mock(GmailApiSender.class);
        when(gmail.isConfigured()).thenReturn(true);

        checkWith(gmail, "smtp.gmail.com").check();

        verify(gmail).verify();
        verify(sender, never()).testConnection();
    }

    @Test
    void aBrokenGmailApiSetupNeverBreaksStartup() {
        GmailApiSender gmail = mock(GmailApiSender.class);
        when(gmail.isConfigured()).thenReturn(true);
        doThrow(new GmailApiSender.GmailApiException("invalid_grant", "lay lai refresh token")).when(gmail).verify();
        MailStartupCheck check = checkWith(gmail, "");

        assertThatCode(check::check).doesNotThrowAnyException();
        doThrow(new IllegalStateException("boom")).when(gmail).verify();
        assertThatCode(check::check).doesNotThrowAnyException();
    }

    @Test
    void aPartialGoogleSetupOnlyWarnsAndFallsBackToTheSmtpCheck() throws Exception {
        GmailApiSender gmail = mock(GmailApiSender.class);
        when(gmail.isConfigured()).thenReturn(false);
        when(gmail.isPartiallyConfigured()).thenReturn(true);
        when(gmail.missing()).thenReturn(java.util.List.of("GOOGLE_REFRESH_TOKEN"));

        checkWith(gmail, "smtp.gmail.com").check();

        verify(gmail, never()).verify();
        verify(sender).testConnection();
    }

    @Test
    void theHintTellsGmailUsersToUseAnAppPasswordWhenLoginFails() {
        assertThat(MailStartupCheck.hint(new AuthenticationFailedException("535"))).contains("App Password");
        assertThat(MailStartupCheck.hint(new MessagingException("timeout"))).contains("MAIL_HOST").contains("587");
    }
}
