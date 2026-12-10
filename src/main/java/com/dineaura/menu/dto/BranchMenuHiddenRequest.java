package com.dineaura.menu.dto;

import jakarta.validation.constraints.NotNull;

public record BranchMenuHiddenRequest(@NotNull Boolean hidden) {
}
