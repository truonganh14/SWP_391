package com.dineaura.customer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CreateOrderRequest(
        /** Tuy chon: ban duoc lay tu phien cua guest token. Neu gui thi phai khop. */
        String tableId,
        String note,
        @NotEmpty List<@Valid Item> orderItems) {

    /** createdBy = ten khach trong phien da dat mon nay. */
    public record Item(@NotBlank String menuItemId, @NotNull @Min(1) Integer quantity, String note,
                       @NotBlank String createdBy) {
    }
}
