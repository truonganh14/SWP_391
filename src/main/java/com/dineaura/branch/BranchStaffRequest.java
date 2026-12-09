package com.dineaura.branch;

import com.dineaura.restaurant.dto.RestaurantProfileRequest.StrictText;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Validated request DTOs for WF2-14 Branch Staff, Manager & KDS Management API.
 * Intentionally excludes ownerId, restaurantId, passwordHash, and system flags so clients cannot forge them.
 */
public final class BranchStaffRequest {
    private static final String NON_BLANK = "(?Us).*\\S.*";
    private static final String PHONE = "\\+?[0-9](?:[0-9 .()-]*[0-9])?";
    private static final String OPTIONAL_PHONE = "|\\+?[0-9](?:[0-9 .()-]*[0-9])?";

    private BranchStaffRequest() {
    }

    public record Create(
            @JsonAlias("name")
            @StrictText @NotBlank @Size(max = 100) @Pattern(regexp = NON_BLANK, message = "must not be blank")
            @Schema(description = "Full name of the operational account", example = "Nguyen Van A")
            String fullName,

            @StrictText @NotBlank @Email @Size(max = 150)
            @Schema(description = "Unique account email", example = "staff.a@dineaura.vn")
            String email,

            @StrictText @NotBlank @Size(min = 6, max = 72) @Pattern(regexp = NON_BLANK, message = "must not be blank")
            @Schema(description = "Required initial password (6-72 chars, <=72 UTF-8 bytes). Hashed via WF1 BCrypt, never returned or logged; account is flagged isFirstLogin=true.",
                    accessMode = Schema.AccessMode.WRITE_ONLY)
            String password,

            @StrictText @Size(max = 20) @Pattern(regexp = PHONE, message = "invalid phone format")
            @Schema(description = "Optional phone number", example = "0901234567")
            String phone,

            @StrictText @Size(max = 500)
            @Schema(description = "Optional avatar URL")
            String avatar,

            @StrictText @NotBlank
            @Schema(description = "Operational role: MANAGER, STAFF, or KDS", example = "STAFF")
            String role
    ) {
    }

    public record Update(
            @JsonAlias("name")
            @StrictText @Size(max = 100) @Pattern(regexp = NON_BLANK, message = "must not be blank")
            @Schema(description = "Updated full name", example = "Nguyen Van B")
            String fullName,

            @StrictText @Size(max = 20) @Pattern(regexp = OPTIONAL_PHONE, message = "invalid phone format")
            @Schema(description = "Updated phone number (empty string clears phone)", example = "0912345678")
            String phone,

            @StrictText @Size(max = 500)
            @Schema(description = "Updated avatar URL (empty string clears avatar)")
            String avatar,

            @StrictText
            @Schema(description = "Optional operational role update (OWNER only: STAFF <-> KDS; MANAGER cannot change roles; no privilege escalation)", example = "KDS")
            String role,

            @StrictText
            @Schema(description = "Optional target branch ObjectId to transfer a STAFF/KDS member within the verified restaurant")
            String targetBranchId
    ) {
    }

    public record AssignManager(
            @JsonAlias("userId")
            @StrictText @NotBlank
            @Schema(description = "ObjectId of an existing active MANAGER in the same restaurant",
                    example = "6748762d9758a962e4dfbd90")
            String managerId
    ) {
    }

    public record AssignStaff(
            @StrictText
            @Schema(description = "Optional expected role (MANAGER, STAFF, or KDS); must match target user's WF1 role",
                    example = "STAFF")
            String role,

            @JsonDeserialize(using = BranchRequest.StrictBoolean.class)
            @Schema(description = "Set true to transfer a STAFF/KDS member from another accessible branch in the same restaurant",
                    example = "false")
            Boolean transfer
    ) {
    }

    public record StatusUpdate(
            @JsonAlias("status")
            @StrictText
            @Schema(description = "Target WF1 account status: ACTIVE or INACTIVE (BANNED is Super-Admin-only and cannot be set here)",
                    example = "INACTIVE")
            String accountStatus,

            @JsonDeserialize(using = BranchRequest.StrictBoolean.class)
            @Schema(description = "Boolean shorthand: true (ACTIVE) or false (INACTIVE)",
                    example = "false")
            Boolean isActive,

            @JsonDeserialize(using = BranchRequest.StrictBoolean.class)
            @Schema(description = "Required true when locking a MANAGER who is also assigned to other branches in the same restaurant, confirming restaurant-wide account lockout.",
                    example = "false")
            Boolean confirmMultiBranch
    ) {
        public StatusUpdate(String accountStatus, Boolean isActive) {
            this(accountStatus, isActive, null);
        }
    }
}
