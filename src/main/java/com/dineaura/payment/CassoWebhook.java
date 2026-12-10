package com.dineaura.payment;

import com.dineaura.common.ApiException;
import com.dineaura.common.ApiResponse;
import com.dineaura.restaurant.BankAccount;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@ConditionalOnProperty(name = "WF5_CASSO_ENABLED", havingValue = "true")
@RequiredArgsConstructor
class CassoWebhook {
    private static final Pattern HEADER = Pattern.compile("t=([0-9]{13}),\\s*v1=([a-fA-F0-9]{128})");
    private static final Pattern CODE = Pattern.compile("(?<![A-Z0-9])DA[A-F0-9]{10}(?![A-Z0-9])");
    private final ObjectMapper json;
    private final PaymentRepository payments;
    private final PaymentLifecycleService lifecycle;
    private final PaymentBankService banks;

    @Value("${WF5_CASSO_TEST_SECRET:}")
    private String testSecret;

    @PostMapping("/api/payments/casso/webhook")
    Object accept(@RequestHeader(value = "X-Casso-Signature", required = false) String signature,
                  @RequestBody JsonNode body) throws Exception {
        JsonNode data = body.path("data");
        if (!data.isObject() || !data.path("id").isIntegralNumber() || !data.path("id").canConvertToLong()
                || data.path("id").longValue() < 0 || body.path("error").asInt(-1) != 0) {
            throw ApiException.badRequest("INVALID_WEBHOOK", "Dữ liệu Casso không hợp lệ.");
        }
        long id = data.path("id").longValue();
        if (id == 0) {
            verify(signature, body, testSecret);
            return ApiResponse.ok(Map.of("status", "test"));
        }

        var code = CODE.matcher(data.path("description").asText().toUpperCase(Locale.ROOT));
        if (!code.find()) return ApiResponse.ok(Map.of("status", "ignored"));
        Payment payment = payments.findFirstByOnlineBankingDescription(code.group()).orElse(null);
        if (payment == null || !Payment.TYPE_ORDER.equals(payment.getPaymentType())) return ApiResponse.ok(Map.of("status", "ignored"));

        BankAccount account = lifecycle.account(payment);
        verify(signature, body, banks.secret(account));
        String number = data.path("accountNumber").asText();
        if (!account.getAccountNumber().equals(number) || !data.path("amount").isIntegralNumber()
                || !data.path("amount").canConvertToLong() || data.path("amount").longValue() <= 0) {
            throw ApiException.badRequest("INVALID_TRANSACTION", "Tài khoản hoặc số tiền Casso không hợp lệ.");
        }
        String reference = data.path("reference").asText().strip();
        lifecycle.confirm(payment, data.path("amount").longValue(), null,
                reference.isEmpty() ? "CASSO-" + id : reference, Long.toString(id));
        return ApiResponse.ok(Map.of("status", "accepted"));
    }

    void verify(String header, JsonNode body, String secret) throws Exception {
        var parsed = HEADER.matcher(header == null ? "" : header);
        if (!parsed.matches() || secret.isBlank()) throw signatureError();
        Instant timestamp = Instant.ofEpochMilli(Long.parseLong(parsed.group(1)));
        if (Duration.between(timestamp, Instant.now()).abs().compareTo(Duration.ofMinutes(10)) > 0) {
            throw signatureError();
        }
        String canonical = json.writer(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .writeValueAsString(json.treeToValue(body, Object.class));
        byte[] expected = signature(secret, parsed.group(1) + "." + canonical);
        if (!MessageDigest.isEqual(expected, HexFormat.of().parseHex(parsed.group(2)))) throw signatureError();
    }

    private static byte[] signature(String key, String value) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
        return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
    }

    private static ApiException signatureError() {
        return ApiException.unauthorized("INVALID_CASSO_SIGNATURE", "Chữ ký Casso không hợp lệ hoặc đã hết hạn.");
    }
}
