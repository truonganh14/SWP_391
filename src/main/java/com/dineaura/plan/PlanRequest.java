package com.dineaura.plan;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Body tao / sua goi dich vu (admin). */
public record PlanRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @Min(0) @Max(1000) Integer order,
        @NotNull List<String> allowedRightKeys,
        @NotNull @Min(1) @Max(1000) Integer numberOfBranch,
        @NotEmpty List<@Valid PriceItem> price,
        Boolean isActive) {

    public record PriceItem(@NotNull @Min(1) @Max(36) Integer numberOfMonths,
                            @NotNull @Min(0) @Max(1_000_000_000L) Long price) {
    }
}
