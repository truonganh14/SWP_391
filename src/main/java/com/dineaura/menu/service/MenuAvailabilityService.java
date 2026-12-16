package com.dineaura.menu.service;

import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.BranchMenuItem;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.menu.dto.MenuFilter;

import java.util.List;
import java.util.Set;

/**
 * WF3-6 & WF3-7 (BR-15, BR-16): Shared menu assembly, availability validation, and effective price resolution.
 */
public interface MenuAvailabilityService {
    List<MenuItemView> branchMenu(String restaurantId, String branchId, boolean customerView, MenuFilter filter);

    Set<String> soldOutToday(String branchId);

    double resolveEffectivePrice(DefaultMenuItem item, BranchMenuItem branchOverride);

    MenuItemView checkOrderableItem(String restaurantId, String branchId, String defaultMenuItemId);

    default void notifyQuotaStatus(String restaurantId, String branchId, Set<String> menuItemIds) {
    }
}
