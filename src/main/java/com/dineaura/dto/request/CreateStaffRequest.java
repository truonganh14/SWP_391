package com.dineaura.dto.request;

import com.dineaura.model.enums.Role;
import com.dineaura.util.Emails;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Tao tai khoan nhan vien. Mat khau tam do he thong sinh va gui qua email (khong nhan tu client).
 * Owner chon duoc MANAGER / STAFF / KDS va bat buoc co branchId; Manager chi tao STAFF / KDS cho chi nhanh cua minh.
 */
public record CreateStaffRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 100) String name,
        @Size(max = 20) @Pattern(regexp = "^[0-9+()\\-. ]*$", message = "so dien thoai khong hop le") String phone,
        @NotNull Role role,
        String branchId
) {
    public String normalizedEmail() {
        return Emails.normalize(email);
    }
}
