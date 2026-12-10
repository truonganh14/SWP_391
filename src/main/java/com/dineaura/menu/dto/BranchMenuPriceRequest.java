package com.dineaura.menu.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record BranchMenuPriceRequest(
        @NotNull @Positive(message = "Gia mon tai chi nhanh phai lon hon 0") Double customPrice
) {
}
