package com.dineaura.dto.response;

import com.dineaura.model.PlanRegistration;
import com.dineaura.model.PlanSnapshot;
import com.dineaura.model.Restaurant;
import com.dineaura.model.User;

import java.time.Instant;

/** Yeu cau dang ky goi kem thong tin nha hang va Owner. */
public record RegistrationView(
        String _id,
        String id,
        String status,
        PlanSnapshot plan,
        String note,
        String reviewNote,
        Instant reviewedAt,
        String subscriptionId,
        RestaurantRef restaurant,
        OwnerRef owner,
        Instant createdAt,
        Instant updatedAt
) {
    public static RegistrationView of(PlanRegistration r, Restaurant restaurant, User owner) {
        return new RegistrationView(r.getId(), r.getId(), r.getStatus(), r.getPlan(), r.getNote(), r.getReviewNote(),
                r.getReviewedAt(), r.getSubscriptionId(), RestaurantRef.from(restaurant), OwnerRef.from(owner),
                r.getCreatedAt(), r.getUpdatedAt());
    }
}
