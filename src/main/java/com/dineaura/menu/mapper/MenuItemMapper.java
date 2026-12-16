package com.dineaura.menu.mapper;

import com.dineaura.common.ApiException;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.BranchMenuItem;
import com.dineaura.menu.Category;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.menu.dto.DefaultMenuItemResponse;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Pure stateless mapper and validation helpers for WF3 Menu entities & DTOs (SRP).
 */
public final class MenuItemMapper {
    private MenuItemMapper() {
    }

    public static DefaultMenuItemResponse toResponse(DefaultMenuItem item, Category category) {
        return DefaultMenuItemResponse.from(item, category);
    }

    public static MenuItemView toBranchMenuView(DefaultMenuItem item, BranchMenuItem branchItem,
                                                Category category, double effectivePrice,
                                                double defaultTaxRate, boolean hidden, boolean isSoldOut) {
        return toBranchMenuView(item, branchItem, category, effectivePrice, defaultTaxRate,
                hidden, isSoldOut, 0, 0, 0, null, false);
    }

    public static MenuItemView toBranchMenuView(DefaultMenuItem item, BranchMenuItem branchItem,
                                                Category category, double effectivePrice,
                                                double defaultTaxRate, boolean hidden, boolean isSoldOut,
                                                int soldToday, int soldThisWeek, int soldThisMonth,
                                                Integer remainingServings, boolean quotaExhausted) {
        return new MenuItemView(
                item.getId(),
                item.getRestaurantId(),
                item.getName(),
                item.getDescription(),
                item.getImages(),
                item.getTags(),
                item.getIngredients(),
                Boolean.TRUE.equals(item.getIsVegetarian()),
                item.getBasePrice(),
                effectivePrice,
                item.getCustomTaxRate() != null ? item.getCustomTaxRate() : defaultTaxRate,
                category == null ? null : new MenuItemView.CategoryRef(category.getId(), category.getName()),
                branchItem == null ? null : branchItem.getId(),
                branchItem != null && branchItem.getCustomPrice() != null,
                hidden,
                isSoldOut,
                item.getCreatedAt(),
                item.getUpdatedAt(),
                branchItem == null ? null : branchItem.getDailyQuota(),
                branchItem == null ? null : branchItem.getWeeklyQuota(),
                branchItem == null ? null : branchItem.getMonthlyQuota(),
                soldToday,
                soldThisWeek,
                soldThisMonth,
                remainingServings,
                quotaExhausted
        );
    }

    public static List<String> cleanUrls(List<String> urls) {
        List<String> cleaned = cleanList(urls);
        for (String url : cleaned) {
            if (!isValidHttpUrl(url)) {
                throw ApiException.badRequest("INVALID_FIELDS", "Link anh mon an phai bat dau bang http:// hoac https://.");
            }
        }
        return cleaned;
    }

    public static boolean isValidHttpUrl(String raw) {
        if (raw == null || raw.isBlank()) return false;
        try {
            URI uri = URI.create(raw.trim());
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null && !uri.getHost().isBlank();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static List<String> cleanList(List<String> values) {
        if (values == null) {
            return new ArrayList<>();
        }
        return values.stream().filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public static boolean matchesSearch(DefaultMenuItem item, String search) {
        if (search == null || search.isBlank()) {
            return true;
        }
        String q = search.trim().toLowerCase(Locale.ROOT);
        return contains(item.getName(), q)
                || contains(item.getDescription(), q)
                || (item.getTags() != null && item.getTags().stream().anyMatch(t -> contains(t, q)))
                || (item.getIngredients() != null && item.getIngredients().stream().anyMatch(t -> contains(t, q)));
    }

    private static boolean contains(String text, String q) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(q);
    }
}
