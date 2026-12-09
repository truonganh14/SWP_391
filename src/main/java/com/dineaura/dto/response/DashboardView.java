package com.dineaura.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Du lieu tong quan cho trang dashboard cua Super Admin. Tien tinh theo tung loai tien te (vd {"VND": 1200000}). */
public record DashboardView(
        Instant generatedAt,
        Restaurants restaurants,
        Branches branches,
        Users users,
        Plans plans,
        Subscriptions subscriptions,
        Registrations registrations,
        Revenue revenue,
        List<PlanPaymentView> recentPayments,
        List<RegistrationView> pendingRegistrations
) {
    public record Restaurants(long total, long active, long inactive, long withoutActivePlan) {
    }

    public record Branches(long total, long active, long inactive) {
    }

    public record Users(long total, Map<String, Long> byRole, long banned, long unverified) {
    }

    public record Plans(long total, long active) {
    }

    /** {@code expiringSoon}: con hieu luc nhung het han trong {@code expiringWithinDays} ngay toi. */
    public record Subscriptions(long active, long expiringSoon, int expiringWithinDays, List<PlanCount> byPlan) {
    }

    public record PlanCount(String planName, long count) {
    }

    public record Registrations(long pending, long approved, long rejected, long cancelled) {
    }

    /** {@code monthly}: 6 thang gan nhat (cu -> moi), thang nao khong co thanh toan thi totals rong. */
    public record Revenue(Map<String, Long> total, Map<String, Long> thisMonth, Map<String, Long> last30Days,
                          List<MonthRevenue> monthly) {
    }

    public record MonthRevenue(String month, Map<String, Long> totals) {
    }
}
