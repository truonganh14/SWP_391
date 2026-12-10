package com.dineaura.menu.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

/**
 * WF3-3 (R002, BR-17): Create default menu item request.
 * Per WF3-15 (Cancelled), tags and ingredients are optional.
 */
public record CreateDefaultMenuItemRequest(
        @NotBlank String name,
        @NotBlank String categoryId,
        String description,
        List<String> images,
        @NotNull @Positive(message = "Gia mon an phai lon hon 0") Double basePrice,
        List<String> tags,
        List<String> ingredients,
        Boolean isVegetarian,
        @DecimalMin(value = "0.0", message = "Thue tuy chinh toi thieu 0%")
        @DecimalMax(value = "100.0", message = "Thue tuy chinh toi da 100%")
        Double customTaxRate
) {
}
