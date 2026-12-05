package com.dineaura.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 6, message = "phai co it nhat 6 ky tu") String password,
        @Size(max = 100) String name
) {
}
