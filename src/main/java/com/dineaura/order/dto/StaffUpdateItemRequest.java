package com.dineaura.order.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Nhan vien sua mon chua nau: so luong moi va/hoac ghi chu (truong nao null thi giu nguyen). */
public record StaffUpdateItemRequest(
        @Min(1) @Max(99) Integer quantity,
        @Size(max = 500) String note) {
}
