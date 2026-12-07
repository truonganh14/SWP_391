package com.dineaura.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Body chi co email: gui lai OTP xac thuc, quen mat khau. */
public record EmailRequest(@NotBlank @Email String email) {
}
