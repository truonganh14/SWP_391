package com.dineaura.payment;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.BankAccount;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.*;

class CassoWebhookTest {
    private final ObjectMapper json = new ObjectMapper();
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final PaymentLifecycleService lifecycle = mock(PaymentLifecycleService.class);
    private final PaymentBankService banks = mock(PaymentBankService.class);
    private final CassoWebhook webhook = new CassoWebhook(json, payments, lifecycle, banks);
    private final String secret = "test-key";

    @Test
    void validatesCassoSignatureAndUsesTransactionIdentity() throws Exception {
        String unsorted = """
                {"error":0,"data":{"id":51,"reference":"REF1","description":"chuyen DAABCDEF1234",
                "amount":99000,"accountNumber":"123456"}}
                """;
        String sorted = """
                {"data":{"accountNumber":"123456","amount":99000,"description":"chuyen DAABCDEF1234","id":51,"reference":"REF1"},"error":0}
                """.strip();
        Payment payment = new Payment();
        BankAccount bank = new BankAccount();
        bank.setAccountNumber("123456");
        when(payments.findFirstByOnlineBankingDescription("DAABCDEF1234")).thenReturn(Optional.of(payment));
        when(lifecycle.account(payment)).thenReturn(bank);
        when(banks.secret(bank)).thenReturn(secret);

        webhook.accept(sign(sorted, Instant.now()), json.readTree(unsorted));
        verify(lifecycle).confirm(payment, 99_000, null, "REF1", "51");
    }

    @Test
    void rejectsTamperingAndExpiredSignatures() throws Exception {
        String data = "{\"data\":{\"id\":0},\"error\":0}";
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> webhook.verify(sign(data, Instant.now()),
                        json.readTree(data.replace(":0}", ":1}")), secret))
                .extracting(ApiException::getErrorCode).isEqualTo("INVALID_CASSO_SIGNATURE");
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> webhook.verify(sign(data, Instant.now().minusSeconds(900)), json.readTree(data), secret))
                .extracting(ApiException::getErrorCode).isEqualTo("INVALID_CASSO_SIGNATURE");
    }

    private String sign(String input, Instant timestamp) throws Exception {
        String value = Long.toString(timestamp.toEpochMilli());
        Mac hmac = Mac.getInstance("HmacSHA512");
        hmac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
        String signature = HexFormat.of().formatHex(hmac.doFinal((value + "." + input)
                .getBytes(StandardCharsets.UTF_8)));
        return "t=" + value + ",v1=" + signature;
    }
}
