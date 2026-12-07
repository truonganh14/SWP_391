package com.dineaura.security;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.DefaultBankAccount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.security.SecureRandom;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(OutputCaptureExtension.class)
class CassoTokenEncryptionServiceTest {
    private final String key = newKey();
    private final CassoTokenEncryptionService crypto = new CassoTokenEncryptionService(key);

    @Test
    void roundTripsAndUsesDifferentIvsForTheSamePayload() {
        String token = "sample-token-Tiếng-Việt";
        var first = crypto.encrypt(token);
        var second = crypto.encrypt(token);
        assertThat(first.iv()).hasSize(24).isNotEqualTo(second.iv());
        assertThat(first.authTag()).hasSize(32);
        assertThat(first.ciphertext()).isNotEqualTo(token).isNotEqualTo(second.ciphertext());
        assertThat(crypto.decrypt(account(first))).isEqualTo(token);
        assertThat(crypto.decrypt(account(second))).isEqualTo(token);
        assertThat(first.toString()).doesNotContain(first.ciphertext(), first.iv(), first.authTag());
    }

    @Test
    void acceptsUnversionedExpressFixture() {
        // Public all-zero test vector generated with Node.js createCipheriv and a 12-byte zero IV.
        var old = account(new CassoTokenEncryptionService.EncryptedToken(
                "a0c8245860060216733bb7b6", "00".repeat(12), "274051b0de81767f52c0205f13f63914"));
        old.setCassoEncryptionVersion(null);
        assertThat(new CassoTokenEncryptionService("00".repeat(32)).decrypt(old)).isEqualTo("node-fixture");
    }

    @Test
    void rejectsWrongKeyAndEachTamperedPartWithoutLoggingInput(CapturedOutput output) {
        String token = "never-log-this-token";
        var first = crypto.encrypt(token);
        var wrongKey = newKey();
        assertCryptoFailure(() -> new CassoTokenEncryptionService(wrongKey).decrypt(account(first)));
        var tampered = account(first);
        tampered.setIv(flip(first.iv()));
        assertCryptoFailure(() -> crypto.decrypt(tampered));
        tampered.setIv(first.iv());
        tampered.setAuthTag(flip(first.authTag()));
        assertCryptoFailure(() -> crypto.decrypt(tampered));
        tampered.setAuthTag(first.authTag());
        tampered.setCassoSecretToken(flip(first.ciphertext()));
        assertCryptoFailure(() -> crypto.decrypt(tampered));
        tampered.setCassoEncryptionVersion(999);
        assertCryptoFailure(() -> crypto.decrypt(tampered));
        assertCryptoFailure(() -> crypto.decrypt(new DefaultBankAccount()));
        assertThat(output.getAll()).contains("authentication failed").doesNotContain(token, key, wrongKey,
                first.ciphertext(), first.iv(), first.authTag());
    }

    @Test
    void failsClosedOnMissingKeyAndRejectsBadConfigurationAtStartup(CapturedOutput output) {
        for (String blank : new String[]{null, "", "   ", "bad\ntoken"}) {
            assertThatThrownBy(() -> crypto.encrypt(blank)).isInstanceOfSatisfying(ApiException.class,
                    failure -> assertThat(failure.getErrorCode()).isEqualTo("INVALID_CASSO_TOKEN"));
        }
        var runner = new ApplicationContextRunner().withUserConfiguration(CassoTokenEncryptionService.class);
        runner.withPropertyValues("app.casso.master-key=").run(context -> {
            assertThat(context).hasNotFailed();
            var disabled = context.getBean(CassoTokenEncryptionService.class);
            assertThatThrownBy(() -> disabled.encrypt("sample")).isInstanceOfSatisfying(ApiException.class,
                    failure -> assertThat(failure.getErrorCode()).isEqualTo("CASSO_KEY_UNAVAILABLE"));
            assertThatThrownBy(() -> disabled.decrypt(new DefaultBankAccount())).isInstanceOfSatisfying(ApiException.class,
                    failure -> assertThat(failure.getErrorCode()).isEqualTo("CASSO_KEY_UNAVAILABLE"));
        });
        String invalid = "Z".repeat(64);
        runner.withPropertyValues("app.casso.master-key=" + invalid).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseMessage("CASSO_MASTER_KEY must contain exactly 64 hexadecimal characters.");
        });
        assertThatThrownBy(() -> new CassoTokenEncryptionService("1234")).isInstanceOf(IllegalStateException.class);
        assertThat(output.getAll()).doesNotContain(invalid, key);
    }

    private static void assertCryptoFailure(Runnable work) {
        assertThatThrownBy(work::run).isInstanceOfSatisfying(ApiException.class,
                failure -> assertThat(failure.getErrorCode()).isEqualTo("CASSO_TOKEN_CRYPTO_ERROR"));
    }

    private static String flip(String hex) {
        return (hex.charAt(0) == '0' ? "1" : "0") + hex.substring(1);
    }

    private static String newKey() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static DefaultBankAccount account(CassoTokenEncryptionService.EncryptedToken token) {
        var account = new DefaultBankAccount();
        account.setCassoSecretToken(token.ciphertext());
        account.setIv(token.iv());
        account.setAuthTag(token.authTag());
        account.setCassoEncryptionVersion(1);
        return account;
    }
}
