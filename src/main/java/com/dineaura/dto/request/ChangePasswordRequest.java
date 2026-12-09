package com.dineaura.dto.request;

import com.dineaura.util.PasswordPolicy;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Doi mat khau. Mat khau cu nhan ca ten "currentPassword" lan "oldPassword" (ten frontend dang gui). */
public record ChangePasswordRequest(
        @JsonAlias("oldPassword") @NotBlank String currentPassword,
        @NotBlank @Size(min = PasswordPolicy.MIN_LENGTH, max = PasswordPolicy.MAX_LENGTH,
                message = PasswordPolicy.MESSAGE)
        @Pattern(regexp = PasswordPolicy.PATTERN, message = PasswordPolicy.MESSAGE) String newPassword
) {
}
