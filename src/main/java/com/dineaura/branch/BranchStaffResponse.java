package com.dineaura.branch;

import com.dineaura.user.User;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.Locale;

/**
 * Safe DTO representing an operational user's profile (from WF1 User) combined with
 * branch assignment state (from WF2). Never exposes password, tokens, or secrets.
 */
public record BranchStaffResponse(
        String userId,
        String id,
        @JsonProperty("_id") String legacyId,
        String fullName,
        String name,
        String email,
        String phone,
        String avatar,
        String role,
        String accountStatus,
        String assignmentStatus,
        String branchId,
        String restaurantId,
        boolean isVerified,
        boolean isFirstLogin,
        Instant assignedAt,
        Instant removedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static BranchStaffResponse from(User user, String branchId, String assignmentStatus,
                                           Instant assignedAt, Instant removedAt) {
        return new BranchStaffResponse(
                user.getId(),
                user.getId(),
                user.getId(),
                user.getName(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getAvatar(),
                user.getRole() == null ? null : user.getRole().name(),
                normalizeAccountStatus(user.getStatus()),
                assignmentStatus,
                branchId,
                user.getRestaurantId(),
                user.getIsVerified(),
                user.getIsFirstLogin(),
                assignedAt,
                removedAt,
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    public static String normalizeAccountStatus(String status) {
        if (status == null || status.isBlank()) {
            return "INACTIVE";
        }
        return switch (status.trim().toLowerCase(Locale.ROOT)) {
            case User.STATUS_ACTIVE -> "ACTIVE";
            case User.STATUS_BANNED -> "BANNED";
            default -> "INACTIVE";
        };
    }
}
