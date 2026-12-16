package com.dineaura.customer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;

/** Mon an hien thi cho chi nhanh: gia da ap gia rieng chi nhanh, thue da ap thue mac dinh, kem dinh muc suat. */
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
        Instant updatedAt,
        Integer dailyQuota,
        Integer weeklyQuota,
        Integer monthlyQuota,
        int soldToday,
        int soldThisWeek,
        int soldThisMonth,
        Integer remainingServings,
        boolean quotaExhausted) {

    /** Backward-compatible constructor when quota fields are not specified. */
    public MenuItemView(
            String id,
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
        this(id, restaurantId, name, description, images, tags, ingredients, isVegetarian,
                basePrice, price, taxRate, category, branchMenuItemId, hasCustomPrice, hidden, isSoldOut,
                createdAt, updatedAt, null, null, null, 0, 0, 0, null, false);
    }

    public record CategoryRef(@JsonProperty("_id") String id, String name) {
    }
}
