package com.dineaura.menu.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record UpdateDefaultMenuItemRequest(
        String name,
        String categoryId,
        String description,
        List<String> images,
        @Positive(message = "Gia mon an phai lon hon 0") Double basePrice,
        List<String> tags,
        List<String> ingredients,
        Boolean isVegetarian,
        @DecimalMin(value = "0.0", message = "Thue tuy chinh toi thieu 0%")
        @DecimalMax(value = "100.0", message = "Thue tuy chinh toi da 100%")
        Double customTaxRate,
        Boolean clearCustomTaxRate
) {
}
