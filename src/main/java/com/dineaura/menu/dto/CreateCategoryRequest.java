package com.dineaura.menu.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateCategoryRequest(@NotBlank String name, Boolean isActive) {
}
