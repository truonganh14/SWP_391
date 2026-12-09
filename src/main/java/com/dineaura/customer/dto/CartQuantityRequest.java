package com.dineaura.customer.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Dat so luong tuyet doi cho mot mon trong gio chung; 0 = bo mon khoi gio. */
public record CartQuantityRequest(@NotNull @Min(0) @Max(99) Integer quantity) {
}
