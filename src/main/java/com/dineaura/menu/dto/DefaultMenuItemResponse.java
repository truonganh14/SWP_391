package com.dineaura.menu.dto;

import com.dineaura.menu.Category;
import com.dineaura.menu.DefaultMenuItem;

import java.time.Instant;
import java.util.List;

public record DefaultMenuItemResponse(
        String _id,
        String id,
        String restaurantId,
        String categoryId,
        CategoryRef category,
        String name,
        String description,
        List<String> images,
        Double basePrice,
        List<String> tags,
        List<String> ingredients,
        boolean isActive,
        boolean isVegetarian,
        Double customTaxRate,
        Instant createdAt,
        Instant updatedAt
) {
    public record CategoryRef(String _id, String id, String name) {
    }

    public static DefaultMenuItemResponse from(DefaultMenuItem item, Category category) {
        CategoryRef catRef = category == null ? null
                : new CategoryRef(category.getId(), category.getId(), category.getName());
        return new DefaultMenuItemResponse(
                item.getId(),
                item.getId(),
                item.getRestaurantId(),
                item.getCategoryId(),
                catRef,
                item.getName(),
                item.getDescription(),
                item.getImages(),
                item.getBasePrice(),
                item.getTags(),
                item.getIngredients(),
                !Boolean.FALSE.equals(item.getIsActive()),
                Boolean.TRUE.equals(item.getIsVegetarian()),
                item.getCustomTaxRate(),
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }
}
