package com.dineaura.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.regex.Pattern;

public final class CassoSignature {
    private static final Pattern HEADER = Pattern.compile("t=([0-9]{13}),\\s*v1=([a-fA-F0-9]{128})");

    private CassoSignature() {}

    public static void verify(ObjectMapper json, String header, JsonNode body, String secret) throws Exception {
        var parsed = HEADER.matcher(header == null ? "" : header);
        if (!parsed.matches() || secret.isBlank()) throw invalid();
        Instant timestamp = Instant.ofEpochMilli(Long.parseLong(parsed.group(1)));
        if (Duration.between(timestamp, Instant.now()).abs().compareTo(Duration.ofMinutes(10)) > 0) throw invalid();
        String canonical = json.writer(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .writeValueAsString(json.treeToValue(body, Object.class));
        Mac mac = Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
        byte[] expected = mac.doFinal((parsed.group(1) + "." + canonical).getBytes(StandardCharsets.UTF_8));
        if (!MessageDigest.isEqual(expected, HexFormat.of().parseHex(parsed.group(2)))) throw invalid();
    }

    private static ApiException invalid() {
        return ApiException.unauthorized("INVALID_CASSO_SIGNATURE", "Chữ ký Casso không hợp lệ hoặc đã hết hạn.");
    }
}
