package com.dineaura.dto.request;

import jakarta.validation.constraints.NotBlank;

/** Super Admin doi trang thai nha hang: "active" (duyet / mo khoa) hoac "inactive" (khoa). */
public record RestaurantStatusRequest(@NotBlank String status) {
}
