package com.dineaura.dto.request;

import com.dineaura.model.enums.Role;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Sua tai khoan nhan vien: moi truong deu tuy chon, truong nao null thi giu nguyen. Khong doi duoc email. */
public record UpdateStaffRequest(
        @Size(min = 1, max = 100) @Pattern(regexp = ".*\\S.*", message = "ten khong duoc de trong") String name,
        @Size(max = 20) @Pattern(regexp = "^[0-9+()\\-. ]*$", message = "so dien thoai khong hop le") String phone,
        Role role,
        String branchId
) {
}
