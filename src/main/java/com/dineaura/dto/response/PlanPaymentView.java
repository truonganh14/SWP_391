package com.dineaura.dto.response;

import com.dineaura.model.PlanPayment;

import java.time.Instant;

/** Mot dong trong lich su thanh toan goi. Tra ca "_id" va "id". */
public record PlanPaymentView(
        String _id,
        String id,
        long amount,
        String currency,
        String method,
        String reference,
        String status,
        Instant paidAt,
        String planId,
        String planName,
        int durationDays,
        Instant periodStart,
        Instant periodEnd,
        String registrationId,
        String subscriptionId,
        RestaurantRef restaurant,
        Instant createdAt
) {
    public static PlanPaymentView of(PlanPayment p, RestaurantRef restaurant) {
        return new PlanPaymentView(p.getId(), p.getId(), p.getAmount(), p.getCurrency(), p.getMethod(),
                p.getReference(), p.getStatus(), p.getPaidAt(), p.getPlanId(), p.getPlanName(), p.getDurationDays(),
                p.getPeriodStart(), p.getPeriodEnd(), p.getRegistrationId(), p.getSubscriptionId(), restaurant,
                p.getCreatedAt());
    }
}
