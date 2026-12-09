package com.dineaura.order.dto;

import jakarta.validation.constraints.NotBlank;

/** Trang thai moi cua mon: cooking, ready hoac served. */
public record ItemStatusRequest(@NotBlank String status) {
}
