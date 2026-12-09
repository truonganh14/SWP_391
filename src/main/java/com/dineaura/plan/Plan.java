package com.dineaura.plan;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Goi dich vu (WF1). Luu o collection "subscriptions" - cung cho voi goi dung thu ma WF2 tao
 * (common/StarterSubscription). Nha hang tro toi goi qua Restaurant.subscriptionId + subscriptionExpireTime.
 */
@Getter
@Setter
@Document("subscriptions")
public class Plan extends BaseDocument {
    /** Cac quyen tinh nang mot goi co the bat. WF2 dang kiem tra 3 quyen dau qua SubscriptionAccess.requireRight. */
    public static final Map<String, String> RIGHTS = new LinkedHashMap<>();

    static {
        RIGHTS.put("manage_branch", "Quan ly chi nhanh");
        RIGHTS.put("manage_room", "Quan ly phong");
        RIGHTS.put("manage_table", "Quan ly ban, ma QR");
        RIGHTS.put("manage_menu", "Quan ly thuc don");
        RIGHTS.put("manage_order", "Goi mon, man hinh bep");
        RIGHTS.put("manage_payment", "Thanh toan VietQR");
        RIGHTS.put("view_report", "Bao cao doanh thu");
    }

    private String name;
    private String description;
    private Integer order = 0;
    private List<String> allowedRightKeys = new ArrayList<>();
    private Integer numberOfBranch = 1;
    private List<Price> price = new ArrayList<>();
    /** Goi ngung ban: khong gan moi cho nha hang, nha hang dang dung van giu. */
    private Boolean isActive = true;

    public boolean hasRight(String right) {
        return allowedRightKeys != null && allowedRightKeys.contains(right);
    }

    @Getter
    @Setter
    public static class Price {
        private Integer numberOfMonths;
        private Long price;
    }
}
