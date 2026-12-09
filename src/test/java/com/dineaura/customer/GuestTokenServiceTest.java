package com.dineaura.customer;

import com.dineaura.common.BankAccount;
import com.dineaura.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GuestTokenServiceTest {
    private static AppProperties props(String secret) {
        return new AppProperties(new AppProperties.Jwt(secret, Duration.ofHours(1), Duration.ofDays(1)),
                new AppProperties.Cors(List.of()));
    }

    private static Guest guest() {
        Guest guest = new Guest();
        guest.setId("guest-1");
        guest.setName("Khach");
        guest.setSessionId("session-1");
        return guest;
    }

    @Test
    void blankSecretUsesTemporaryKeyInsteadOfFailingStartup() {
        for (String secret : new String[]{"", "   ", null}) {
            var service = new GuestTokenService(props(secret));
            var principal = service.parse(service.generate(guest(), false));
            assertThat(principal.guestId()).isEqualTo("guest-1");
            assertThat(principal.sessionId()).isEqualTo("session-1");
        }
    }

    @Test
    void configuredSecretStillSignsTokens() {
        var service = new GuestTokenService(props("0123456789abcdef0123456789abcdef"));
        assertThat(service.parse(service.generate(guest(), true)).seeding()).isTrue();
    }

    @Test
    void publicBankAccountKeepsAccountNumberButNotCassoToken() {
        BankAccount account = new BankAccount();
        account.setBankPin("970422");
        account.setAccountNumber("0123456789");
        account.setCassoSecretToken("secret");
        var view = PublicBankAccount.of(account);
        assertThat(view.accountNumber()).isEqualTo("0123456789");
        assertThat(view.toString()).doesNotContain("secret");
        assertThat(PublicBankAccount.of(null)).isNull();
    }
}
