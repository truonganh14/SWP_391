package com.dineaura.dto.response;

import com.dineaura.model.User;

import java.time.Instant;

/** Tai khoan nhan vien tra ve cho Owner / Manager (khong kem mat khau). Tra ca "_id" va "id". */
public record StaffAccountView(
        String _id,
        String id,
        String email,
        String name,
        String phone,
        String role,
        String status,
        boolean isActive,
        boolean isFirstLogin,
        boolean temporarilyLocked,
        String restaurantId,
        String branchId,
        String branchName,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static StaffAccountView of(User u, String branchName) {
        return new StaffAccountView(u.getId(), u.getId(), u.getEmail(), u.getName(), u.getPhone(),
                u.getRole() == null ? null : u.getRole().name(), u.getStatus(), u.accountActive(),
                u.getIsFirstLogin(), u.temporarilyLocked(Instant.now()), u.getRestaurantId(), u.getBranchId(),
                branchName, u.getLastLoginAt(), u.getCreatedAt(), u.getUpdatedAt());
    }
}
