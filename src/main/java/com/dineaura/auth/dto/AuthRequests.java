package com.dineaura.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body cua cac API /auth. Gom chung 1 file vi deu la record ngan. */
public final class AuthRequests {
    private AuthRequests() {
    }

    /** Mat khau moi: 8-72 ky tu, co ca chu va so. */
    public static final String PASSWORD_RULE = "^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$";
    public static final String PASSWORD_MESSAGE = "phai dai 8-72 ky tu va co ca chu lan so";
    public static final String OTP_RULE = "^[0-9]{6}$";

    public record Signup(@NotBlank @Email String email,
                         @NotBlank @Pattern(regexp = PASSWORD_RULE, message = PASSWORD_MESSAGE) String password,
                         @Size(max = 100) String name) {
    }

    public record Login(@NotBlank @Email String email, @NotBlank String password) {
    }

    public record Refresh(String refreshToken) {
    }

    public record EmailOnly(@NotBlank @Email String email) {
    }

    public record VerifyEmail(@NotBlank @Email String email,
                              @NotBlank @Pattern(regexp = OTP_RULE, message = "gom 6 chu so") String otp,
                              @Size(max = 64) String captchaId, @Size(max = 16) String captchaAnswer) {
    }

    public record ResetPassword(@NotBlank @Email String email,
                                @NotBlank @Pattern(regexp = OTP_RULE, message = "gom 6 chu so") String otp,
                                @NotBlank @Pattern(regexp = PASSWORD_RULE, message = PASSWORD_MESSAGE)
                                String newPassword,
                                @Size(max = 64) String captchaId, @Size(max = 16) String captchaAnswer) {
    }

    public record ChangePassword(@NotBlank String currentPassword,
                                 @NotBlank @Pattern(regexp = PASSWORD_RULE, message = PASSWORD_MESSAGE)
                                 String newPassword) {
    }
}
