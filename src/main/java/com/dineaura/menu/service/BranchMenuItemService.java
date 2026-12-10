package com.dineaura.menu.service;

import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.BranchMenuItem;
import com.dineaura.menu.BranchMenuItemSoldOut;
import com.dineaura.menu.dto.MenuFilter;

import java.util.List;

/**
 * WF3-8 (R011, BM02) & WF3-10 (KDS03, BR-16): Branch menu overrides and realtime sold-out management.
 */
public interface BranchMenuItemService {
    List<MenuItemView> listBranchMenu(String branchId, MenuFilter filter);

    BranchMenuItem updateCustomPrice(String branchId, String defaultMenuItemId, Double customPrice);

    BranchMenuItem resetCustomPrice(String branchId, String defaultMenuItemId);

    BranchMenuItem updateHidden(String branchId, String defaultMenuItemId, boolean hidden);

    BranchMenuItemSoldOut updateSoldOut(String branchId, String defaultMenuItemId, boolean isSoldOut);
}
