package com.dineaura.dto.response;

import com.dineaura.model.PlanSnapshot;
import com.dineaura.model.Subscription;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Subscription tra ve client; "status" la trang thai thuc te (da tinh het han).
 *
 * <p>Cuoi record la cac truong theo hop dong cua frontend chinh (backend Express cu): {@code subscriptionId} la id
 * cua GOI (frontend doi chieu voi danh sach goi), {@code name} la ten goi, {@code numberOfBranch / numberOfStaff /
 * numberOfKDS} la gioi han (999 = khong gioi han) va {@code allowedRightKeys} la cac tinh nang cua goi.
 */
public record SubscriptionView(
        String _id,
        String id,
        String restaurantId,
        String registrationId,
        PlanSnapshot plan,
        Instant startDate,
        Instant endDate,
        String status,
        long daysRemaining,
        Instant createdAt,
        String subscriptionId,
        String name,
        int numberOfBranch,
        int numberOfStaff,
        int numberOfKDS,
        List<String> allowedRightKeys
) {
    public static SubscriptionView from(Subscription s, Instant now) {
        String status = s.effectiveStatus(now);
        long days = Subscription.STATUS_ACTIVE.equals(status) && s.getEndDate() != null
                ? (long) Math.ceil(Duration.between(now, s.getEndDate()).toSeconds() / 86400.0)
                : 0;
        PlanSnapshot plan = s.getPlan();
        List<String> rights = plan == null || plan.getPermissions() == null ? List.of()
                : List.copyOf(plan.getPermissions());
        boolean hasKds = rights.stream().anyMatch("KDS"::equalsIgnoreCase);
        return new SubscriptionView(s.getId(), s.getId(), s.getRestaurantId(), s.getRegistrationId(), plan,
                s.getStartDate(), s.getEndDate(), status, days, s.getCreatedAt(),
                plan == null ? null : plan.getPlanId(), plan == null ? null : plan.getName(),
                plan == null || plan.getMaxBranches() == null ? PlanCatalogView.UNLIMITED : plan.getMaxBranches(),
                plan == null || plan.getMaxStaff() == null ? PlanCatalogView.UNLIMITED : plan.getMaxStaff(),
                hasKds ? PlanCatalogView.UNLIMITED : 0, rights);
    }
}
