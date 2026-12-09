package com.dineaura.customer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record UpdateOrderItemsRequest(@NotEmpty List<@Valid Item> orderItems) {

    /** quantity chi duoc giam (muon tang thi dat don moi); null = giu nguyen. */
    public record Item(@NotBlank String orderItemId, @Min(0) Integer quantity, String note,
                       @NotBlank String updatedBy) {
    }
}
