package com.dineaura.dto.response;

import com.dineaura.model.Plan;
import com.dineaura.util.PlanPricing;

import java.util.ArrayList;
import java.util.List;

/**
 * Goi dich vu theo hop dong cua frontend ({@code GET /api/subscriptions}, giong backend Express cu): bang gia theo
 * so thang {@code price[]}, gioi han {@code numberOfBranch / numberOfStaff / numberOfKDS} (999 = khong gioi han) va
 * {@code allowedRightKeys}. Kem cac truong goc cua Plan de dung cho cac man hinh khac.
 */
public record PlanCatalogView(
        String _id,
        String id,
        String name,
        String description,
        int order,
        List<Tier> price,
        String currency,
        int numberOfBranch,
        int numberOfStaff,
        int numberOfKDS,
        List<String> allowedRightKeys,
        List<String> features,
        int durationDays,
        Integer maxBranches,
        Integer maxStaff,
        Integer maxTables
) {
    /** Gia tri frontend hieu la "khong gioi han". */
    public static final int UNLIMITED = 999;

    public record Tier(int numberOfMonths, long price) {
    }

    public static PlanCatalogView of(Plan plan, int order) {
        List<Tier> tiers = new ArrayList<>();
        for (int months : PlanPricing.TIER_MONTHS) {
            tiers.add(new Tier(months, PlanPricing.priceFor(plan, months)));
        }
        List<String> rights = plan.getPermissions() == null ? List.of() : List.copyOf(plan.getPermissions());
        boolean hasKds = rights.stream().anyMatch("KDS"::equalsIgnoreCase);
        return new PlanCatalogView(plan.getId(), plan.getId(), plan.getName(), plan.getDescription(), order, tiers,
                plan.getCurrency(), limit(plan.getMaxBranches()), limit(plan.getMaxStaff()), hasKds ? UNLIMITED : 0,
                rights, plan.getFeatures() == null ? List.of() : plan.getFeatures(), plan.getDurationDays(),
                plan.getMaxBranches(), plan.getMaxStaff(), plan.getMaxTables());
    }

    private static int limit(Integer max) {
        return max == null ? UNLIMITED : max;
    }
}
