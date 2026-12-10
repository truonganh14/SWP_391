package com.dineaura.menu.dto;

import jakarta.validation.constraints.NotNull;

public record BranchMenuSoldOutRequest(@NotNull Boolean isSoldOut) {
}
