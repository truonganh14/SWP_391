package com.dineaura.customer;

import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.dto.MenuFilter;
import com.dineaura.menu.service.MenuAvailabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * Facade menu cho WF4 khach hang, uy quyen cho WF3 MenuAvailabilityService (BR-15, BR-16)
 * de khong trung lap logic va khong dong vao API signature cua WF4.
 */
@Service
@RequiredArgsConstructor
public class CustomerMenuService {
    private final MenuAvailabilityService menuAvailabilityService;

    public record Filter(String search, String categoryId, Boolean isVegetarian, Double minPrice, Double maxPrice) {
        public static final Filter NONE = new Filter(null, null, null, null, null);
    }

    public List<MenuItemView> branchMenu(String restaurantId, String branchId, boolean customerView, Filter f) {
        MenuFilter mapped = f == null
                ? MenuFilter.NONE
                : new MenuFilter(f.search(), f.categoryId(), f.isVegetarian(), f.minPrice(), f.maxPrice());
        return menuAvailabilityService.branchMenu(restaurantId, branchId, customerView, mapped);
    }

    public Set<String> soldOutToday(String branchId) {
        return menuAvailabilityService.soldOutToday(branchId);
    }

    public void notifyQuotaStatus(String restaurantId, String branchId, Set<String> menuItemIds) {
        menuAvailabilityService.notifyQuotaStatus(restaurantId, branchId, menuItemIds);
    }
}
