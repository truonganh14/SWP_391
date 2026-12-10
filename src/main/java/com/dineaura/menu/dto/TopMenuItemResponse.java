package com.dineaura.menu.dto;

public record TopMenuItemResponse(
        String itemId,
        String menuItemId,
        String name,
        long quantity,
        long totalQuantity,
        double revenue,
        long totalRevenue
) {
}
