package com.dineaura.customer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;

/** Mon an hien thi cho chi nhanh: gia da ap gia rieng chi nhanh, thue da ap thue mac dinh. */
public record MenuItemView(
        @JsonProperty("_id") String id,
        String restaurantId,
        String name,
        String description,
        List<String> images,
        List<String> tags,
        List<String> ingredients,
        boolean isVegetarian,
        Double basePrice,
        double price,
        double taxRate,
        CategoryRef category,
        String branchMenuItemId,
        boolean hasCustomPrice,
        boolean hidden,
        boolean isSoldOut,
        Instant createdAt,
        Instant updatedAt) {

    public record CategoryRef(@JsonProperty("_id") String id, String name) {
    }
}
