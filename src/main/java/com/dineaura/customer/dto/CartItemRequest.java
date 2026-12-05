package com.dineaura.customer.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** Them mon vao gio chung: quantity la so luong cong them (mac dinh 1). */
public record CartItemRequest(@NotBlank String menuItemId, @Min(1) @Max(99) Integer quantity) {
}
