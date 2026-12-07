package com.dineaura.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Owner tao / cap nhat thong tin nha hang. Field tuy chon de trong (null) = giu nguyen khi cap nhat. */
public record RestaurantRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 500) String logoLink,
        @Size(max = 10) String currency,
        @Size(max = 60) String timezone,
        @DecimalMin("0") @DecimalMax("100") Double taxRate
) {
}
