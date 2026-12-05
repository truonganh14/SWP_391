package com.dineaura.customer.dto;

import jakarta.validation.constraints.NotBlank;

public record PayOnlineRequest(@NotBlank String restaurantId, @NotBlank String branchId, @NotBlank String tableId) {
}
