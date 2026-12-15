package com.dineaura.restaurant;

import com.dineaura.common.ApiException;
import com.dineaura.common.ApiResponse;
import com.dineaura.common.CassoSignature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@RequiredArgsConstructor
class SubscriptionCassoWebhook {
    private static final Pattern CODE = Pattern.compile("(?<![A-Z0-9])SUB[A-F0-9]{24}(?![A-Z0-9])");
    private final ObjectMapper json;
    private final SubscriptionBilling billing;

    @Value("${PLATFORM_BILLING_CASSO_SECRET:}")
    private String secret;

    @PostMapping("/api/subscriptions/casso/webhook")
    Object receive(@RequestHeader(value = "X-Casso-Signature", required = false) String signature,
                   @RequestBody JsonNode body) throws Exception {
        CassoSignature.verify(json, signature, body, secret);
        var data = body.path("data");
        var id = data.path("id");
        if (body.path("error").asInt(-1) != 0 || !id.isIntegralNumber()
                || !id.canConvertToLong() || id.longValue() < 0) {
            throw ApiException.badRequest("INVALID_WEBHOOK", "Dữ liệu Casso không hợp lệ.");
        }
        if (id.longValue() == 0) return ApiResponse.ok(Map.of("status", "test"));
        var code = CODE.matcher(data.path("description").asText().toUpperCase(Locale.ROOT));
        if (!code.find()) return ApiResponse.ok(Map.of("status", "ignored"));
        var amount = data.path("amount");
        if (!amount.isIntegralNumber() || !amount.canConvertToLong() || amount.longValue() <= 0) {
            throw ApiException.badRequest("INVALID_TRANSACTION", "Số tiền Casso không hợp lệ.");
        }
        boolean confirmed = billing.confirm(code.group(), id.longValue(), amount.longValue(), data.path("accountNumber").asText());
        return ApiResponse.ok(Map.of("status", confirmed ? "accepted" : "ignored"));
    }
}
