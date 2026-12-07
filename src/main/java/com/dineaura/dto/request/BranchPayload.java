package com.dineaura.dto.request;

import com.dineaura.model.Branch;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Noi dung tao / sua chi nhanh, doc "long" tu JSON de nhan duoc moi kieu ma frontend gui:
 * <ul>
 *   <li>id chi nhanh (khi sua o {@code PUT /api/branches/}) nam o {@code id}, {@code branchId} hoac {@code _id};</li>
 *   <li>gio mo cua o {@code openningHours} (viet sai chinh ta nhu backend cu) hoac {@code openingHours};</li>
 *   <li>moi truong deu tuy chon: truong vang mat = giu nguyen khi sua (vd chi gui {@code customBankAccount});</li>
 *   <li>truong khong biet (restaurantId, ...) bi bo qua.</li>
 * </ul>
 * Viec kiem tra hop le (bat buoc khi tao, dinh dang gio) nam o {@code BranchManagementService}.
 */
public record BranchPayload(
        String id,
        String name,
        String address,
        String phone,
        List<Branch.OpeningHour> openingHours,
        BankPayload bank
) {
    /** Tai khoan ngan hang cua chi nhanh; truong null = khong thay doi. */
    public record BankPayload(String bankName, String bankPin, String accountName, String accountNumber,
                              String cassoSecretToken) {
        public boolean isEmpty() {
            return bankName == null && bankPin == null && accountName == null && accountNumber == null
                    && cassoSecretToken == null;
        }
    }

    public static BranchPayload from(JsonNode body) {
        if (body == null || !body.isObject()) {
            return new BranchPayload(null, null, null, null, null, null);
        }
        String id = firstText(body, "id", "branchId", "_id");

        List<Branch.OpeningHour> hours = null;
        JsonNode hoursNode = body.get("openningHours") != null && body.get("openningHours").isArray()
                ? body.get("openningHours") : body.get("openingHours");
        if (hoursNode != null && hoursNode.isArray()) {
            hours = new ArrayList<>();
            for (JsonNode h : hoursNode) {
                Branch.OpeningHour oh = new Branch.OpeningHour();
                oh.setDayOfWeek(text(h, "dayOfWeek"));
                oh.setOpenTime(text(h, "openTime"));
                oh.setCloseTime(text(h, "closeTime"));
                hours.add(oh);
            }
        }

        BankPayload bank = null;
        JsonNode bankNode = body.get("customBankAccount");
        if (bankNode != null && bankNode.isObject()) {
            bank = new BankPayload(text(bankNode, "bankName"), text(bankNode, "bankPin"),
                    text(bankNode, "accountName"), text(bankNode, "accountNumber"),
                    text(bankNode, "cassoSecretToken"));
        }
        return new BranchPayload(id, text(body, "name"), text(body, "address"), text(body, "phone"), hours, bank);
    }

    /** Gia tri chuoi da trim; null neu vang mat hoac rong. */
    private static String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode v = node.get(field);
        if (v == null || v.isNull() || v.isContainerNode()) return null;
        String s = v.asText().trim();
        return s.isEmpty() ? null : s;
    }

    private static String firstText(JsonNode node, String... fields) {
        for (String f : fields) {
            String s = text(node, f);
            if (s != null) return s;
        }
        return null;
    }
}
