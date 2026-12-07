package com.dineaura.dto.response;

import com.dineaura.model.Branch;

import java.time.Instant;
import java.util.List;

/** Chi nhanh kem nha hang chu quan, danh cho Super Admin. */
public record BranchAdminView(
        String _id,
        String id,
        String restaurantId,
        String name,
        String address,
        String phone,
        List<Branch.OpeningHour> openingHours,
        boolean isActive,
        RestaurantRef restaurant,
        Instant createdAt,
        Instant updatedAt
) {
    public static BranchAdminView of(Branch b, RestaurantRef restaurant) {
        return new BranchAdminView(b.getId(), b.getId(), b.getRestaurantId(), b.getName(), b.getAddress(),
                b.getPhone(), b.getOpeningHours(), Boolean.TRUE.equals(b.getIsActive()), restaurant,
                b.getCreatedAt(), b.getUpdatedAt());
    }
}
