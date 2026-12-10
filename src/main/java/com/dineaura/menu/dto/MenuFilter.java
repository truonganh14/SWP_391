package com.dineaura.menu.dto;

public record MenuFilter(
        String search,
        String categoryId,
        Boolean isVegetarian,
        Double minPrice,
        Double maxPrice
) {
    public static final MenuFilter NONE = new MenuFilter(null, null, null, null, null);
}
