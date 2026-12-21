package com.dineaura.customer;

import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.inventory.InventoryService;
import com.dineaura.menu.dto.MenuFilter;
import com.dineaura.menu.service.MenuAvailabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Facade menu cho WF4 khach hang, uy quyen cho WF3 MenuAvailabilityService (BR-15, BR-16)
 * de khong trung lap logic va khong dong vao API signature cua WF4.
 */
@Service
@RequiredArgsConstructor
public class CustomerMenuService {
    private final MenuAvailabilityService menuAvailabilityService;
    private final InventoryService inventory;

    // Bo loc thuc don: tu khoa, danh muc, mon chay, khoang gia
    public record Filter(String search, String categoryId, Boolean isVegetarian, Double minPrice, Double maxPrice) {
        public static final Filter NONE = new Filter(null, null, null, null, null);
    }

    // Thuc don chi nhanh; khach xem thi gioi han so phan theo kho (het mon)
    public List<MenuItemView> branchMenu(String restaurantId, String branchId, boolean customerView, Filter f) {
        MenuFilter mapped = f == null
                ? MenuFilter.NONE
                : new MenuFilter(f.search(), f.categoryId(), f.isVegetarian(), f.minPrice(), f.maxPrice());
        List<MenuItemView> menu = menuAvailabilityService.branchMenu(restaurantId, branchId, customerView, mapped);
        if (!customerView) return menu;
        Map<String, Integer> portions = inventory.portionsLeft(restaurantId, branchId);
        return portions.isEmpty() ? menu : menu.stream().map(item -> limitByStock(item, portions.get(item.id()))).toList();
    }

    /**
     * BR5-38: so suat con lai cua khach la so nho hon giua dinh muc (BR3-16) va so phan kho con dat duoc;
     * kho het phan thi mon hien "Het mon" (khong an), giong mon het do kho o BR5-13.
     */
    private static MenuItemView limitByStock(MenuItemView m, Integer stock) {
        if (stock == null) return m;
        Integer remaining = m.remainingServings() == null ? stock : Math.min(m.remainingServings(), stock);
        return new MenuItemView(m.id(), m.restaurantId(), m.name(), m.description(), m.images(), m.tags(),
                m.ingredients(), m.isVegetarian(), m.basePrice(), m.price(), m.taxRate(), m.category(),
                m.branchMenuItemId(), m.hasCustomPrice(), m.hidden(), m.isSoldOut() || stock <= 0, m.createdAt(),
                m.updatedAt(), m.dailyQuota(), m.weeklyQuota(), m.monthlyQuota(), m.soldToday(), m.soldThisWeek(),
                m.soldThisMonth(), remaining, m.quotaExhausted());
    }

    // Danh sach mon het hom nay cua chi nhanh
    public Set<String> soldOutToday(String branchId) {
        return menuAvailabilityService.soldOutToday(branchId);
    }

    // Bao het suat dinh muc (realtime) sau khi dat / sua don
    public void notifyQuotaStatus(String restaurantId, String branchId, Set<String> menuItemIds) {
        menuAvailabilityService.notifyQuotaStatus(restaurantId, branchId, menuItemIds);
    }
}
