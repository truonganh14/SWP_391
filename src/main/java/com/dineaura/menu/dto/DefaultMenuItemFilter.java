package com.dineaura.menu.dto;

public record DefaultMenuItemFilter(
        String search,
        String categoryId,
        Double minPrice,
        Double maxPrice,
        Boolean isVegetarian,
        Boolean isActive,
        int page,
        int limit
) {
}
