package com.dineaura.dto.response;

import com.dineaura.model.User;

import java.time.Instant;

/** Du lieu user tra ve client (khong bao gio kem mat khau). Tra ca "_id" va "id" cho frontend. */
public record UserResponse(
        String _id,
        String id,
        String email,
        String name,
        String phone,
        String avatar,
        String role,
        String status,
        boolean isVerified,
        boolean isFirstLogin,
        String restaurantId,
        String branchId,
        Instant createdAt,
        Instant updatedAt
) {
    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getId(), u.getEmail(), u.getName(), u.getPhone(), u.getAvatar(),
                u.getRole() == null ? null : u.getRole().name(), u.getStatus(), u.getIsVerified(), u.getIsFirstLogin(),
                u.getRestaurantId(), u.getBranchId(), u.getCreatedAt(), u.getUpdatedAt());
    }
}
