package com.dineaura.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** captchaId / captchaAnswer chi can khi dang nhap sai mat khau qua so lan cho phep (GET /auth/captcha). */
public record LoginRequest(@NotBlank @Email String email, @NotBlank String password, String captchaId,
                           String captchaAnswer) {
}
