package com.dineaura.dto.request;

import jakarta.validation.constraints.NotBlank;

public record PayOnlineRequest(@NotBlank String restaurantId, @NotBlank String branchId, @NotBlank String tableId) {
}
