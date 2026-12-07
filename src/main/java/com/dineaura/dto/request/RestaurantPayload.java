package com.dineaura.dto.request;

import com.dineaura.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Noi dung sua nha hang ({@code PUT /api/restaurants/}), doc "long" tu JSON: moi truong deu tuy chon (vang mat =
 * giu nguyen); cai dat nam trong {@code settings: {taxRate, currency, timezone}} (hoac truc tiep ngoai cung);
 * tai khoan ngan hang mac dinh nam trong {@code defaultBankAccount}.
 */
public record RestaurantPayload(
        String name,
        String logoLink,
        String currency,
        String timezone,
        Double taxRate,
        BranchPayload.BankPayload bank
) {
    public static RestaurantPayload from(JsonNode body) {
        if (body == null || !body.isObject()) {
            return new RestaurantPayload(null, null, null, null, null, null);
        }
        JsonNode settings = body.get("settings") != null && body.get("settings").isObject() ? body.get("settings") : null;

        BranchPayload.BankPayload bank = null;
        JsonNode bankNode = body.get("defaultBankAccount");
        if (bankNode != null && bankNode.isObject()) {
            bank = new BranchPayload.BankPayload(text(bankNode, "bankName"), text(bankNode, "bankPin"),
                    text(bankNode, "accountName"), text(bankNode, "accountNumber"), text(bankNode, "cassoSecretToken"));
        }
        return new RestaurantPayload(text(body, "name"), text(body, "logoLink"),
                firstText("currency", settings, body), firstText("timezone", settings, body),
                taxRate(settings != null && settings.has("taxRate") ? settings : body), bank);
    }

    private static Double taxRate(JsonNode node) {
        JsonNode v = node.get("taxRate");
        if (v == null || v.isNull()) return null;
        if (v.isNumber()) return v.doubleValue();
        try {
            return Double.valueOf(v.asText().trim());
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("INVALID_FIELDS", "taxRate phai la so tu 0 den 100.");
        }
    }

    private static String firstText(String field, JsonNode... nodes) {
        for (JsonNode n : nodes) {
            String s = text(n, field);
            if (s != null) return s;
        }
        return null;
    }

    private static String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode v = node.get(field);
        if (v == null || v.isNull() || v.isContainerNode()) return null;
        String s = v.asText().trim();
        return s.isEmpty() ? null : s;
    }
}
