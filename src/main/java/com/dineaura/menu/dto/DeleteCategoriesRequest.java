package com.dineaura.menu.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record DeleteCategoriesRequest(@NotEmpty List<String> categoryIds) {
}
