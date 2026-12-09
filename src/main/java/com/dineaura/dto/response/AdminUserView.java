package com.dineaura.dto.response;

import com.dineaura.model.User;

import java.time.Instant;

/** Tai khoan nhin tu goc do Super Admin (khong kem mat khau). Tra ca "_id" va "id". */
public record AdminUserView(
        String _id,
        String id,
        String email,
        String name,
        String phone,
        String role,
        String status,
        boolean isActive,
        boolean isVerified,
        boolean isFirstLogin,
        boolean temporarilyLocked,
        Instant lockedUntil,
        int failedLoginAttempts,
        RestaurantRef restaurant,
        String branchId,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminUserView of(User u, RestaurantRef restaurant) {
        Instant now = Instant.now();
        boolean locked = u.temporarilyLocked(now);
        return new AdminUserView(u.getId(), u.getId(), u.getEmail(), u.getName(), u.getPhone(),
                u.getRole() == null ? null : u.getRole().name(), u.getStatus(), u.accountActive(),
                u.getIsVerified(), u.getIsFirstLogin(), locked, locked ? u.getLockedUntil() : null,
                u.getFailedLoginAttempts(), restaurant, u.getBranchId(), u.getLastLoginAt(),
                u.getCreatedAt(), u.getUpdatedAt());
    }
}
