package com.dineaura.util;

import com.dineaura.model.Plan;

import java.util.List;

/**
 * Quy doi gia goi theo "so thang" ma frontend dung (1 / 3 / 6 / 12 thang). Gia mot thang = gia goi * 30 / so ngay
 * cua goi, gia {@code n} thang = gia thang * n (khong giam gia theo ky han).
 */
public final class PlanPricing {
    public static final int DAYS_PER_MONTH = 30;
    public static final List<Integer> TIER_MONTHS = List.of(1, 3, 6, 12);
    public static final int MAX_MONTHS = 36;

    private PlanPricing() {
    }

    public static long monthlyPrice(Plan plan) {
        if (plan.getDurationDays() <= 0) return plan.getPrice();
        return Math.round(plan.getPrice() * (double) DAYS_PER_MONTH / plan.getDurationDays());
    }

    public static long priceFor(Plan plan, int months) {
        return monthlyPrice(plan) * months;
    }
}
