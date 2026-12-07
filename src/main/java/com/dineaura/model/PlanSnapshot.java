package com.dineaura.model;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Ban chup noi dung goi tai thoi diem Owner dang ky. Admin sua goi sau do khong lam doi
 * dieu Owner da dang ky / da duoc duyet (gia, thoi han, gioi han).
 */
@Getter
@Setter
public class PlanSnapshot {
    @Field(targetType = FieldType.OBJECT_ID)
    private String planId;

    private String name;
    private long price;
    private String currency;
    private int durationDays;
    private List<String> features = new ArrayList<>();
    private Set<String> permissions = new LinkedHashSet<>();
    private Integer maxBranches;
    private Integer maxTables;
    private Integer maxStaff;

    /** Goi co bao gom tinh nang {@code permission} khong (khong phan biet hoa thuong). */
    public boolean hasPermission(String permission) {
        return permission != null && permissions != null && permissions.stream().anyMatch(permission::equalsIgnoreCase);
    }

    public static PlanSnapshot of(Plan plan) {
        PlanSnapshot s = new PlanSnapshot();
        s.planId = plan.getId();
        s.name = plan.getName();
        s.price = plan.getPrice();
        s.currency = plan.getCurrency();
        s.durationDays = plan.getDurationDays();
        s.features = plan.getFeatures() == null ? new ArrayList<>() : new ArrayList<>(plan.getFeatures());
        s.permissions = plan.getPermissions() == null ? new LinkedHashSet<>()
                : new LinkedHashSet<>(plan.getPermissions());
        s.maxBranches = plan.getMaxBranches();
        s.maxTables = plan.getMaxTables();
        s.maxStaff = plan.getMaxStaff();
        return s;
    }
}
