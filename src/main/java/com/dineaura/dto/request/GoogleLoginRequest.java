package com.dineaura.dto.request;

import jakarta.validation.constraints.NotBlank;

/** {@code code} la ma Google gui ve redirect URI cua frontend; {@code redirectUri} phai dung cai da dung khi xin ma. */
public record GoogleLoginRequest(@NotBlank String code, @NotBlank String redirectUri) {
}
