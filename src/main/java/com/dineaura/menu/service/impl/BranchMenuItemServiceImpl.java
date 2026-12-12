package com.dineaura.menu.service.impl;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.BranchMenuItem;
import com.dineaura.menu.BranchMenuItemRepository;
import com.dineaura.menu.BranchMenuItemSoldOut;
import com.dineaura.menu.BranchMenuItemSoldOutRepository;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.menu.DefaultMenuItemRepository;
import com.dineaura.menu.dto.MenuFilter;
import com.dineaura.menu.service.BranchMenuItemService;
import com.dineaura.menu.service.MenuAvailabilityService;
import com.dineaura.menu.service.MenuBusinessDay;
import com.dineaura.menu.service.MenuRealtimePublisher;
import com.dineaura.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * WF3-8 & WF3-10: Implements branch menu pricing, hide/show toggle, and realtime KDS sold-out state.
 * Tenant isolation is enforced through shared TenantService.requireBranch(branchId).
 */
@Service
@RequiredArgsConstructor
public class BranchMenuItemServiceImpl implements BranchMenuItemService {
    private final MenuAvailabilityService menuAvailabilityService;
    private final DefaultMenuItemRepository defaultMenuItemRepository;
    private final BranchMenuItemRepository branchMenuItemRepository;
    private final BranchMenuItemSoldOutRepository soldOutRepository;
    private final TenantService tenantService;
    private final MenuRealtimePublisher realtimePublisher;

    @Override
    public List<MenuItemView> listBranchMenu(String branchId, MenuFilter filter) {
        Branch branch = requireBranchWithKitchen(branchId);
        return menuAvailabilityService.branchMenu(
                branch.getRestaurantId(), branch.getId(), false, filter == null ? MenuFilter.NONE : filter);
    }

    @Override
    public BranchMenuItem updateCustomPrice(String branchId, String defaultMenuItemId, Double customPrice) {
        if (customPrice == null || customPrice <= 0) {
            throw ApiException.badRequest("INVALID_FIELDS", "Gia mon tai chi nhanh phai lon hon 0.");
        }
        Branch branch = tenantService.requireBranch(Ids.require(branchId, "branchId"));
        DefaultMenuItem defaultItem = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());

        BranchMenuItem branchItem = getOrCreateBranchItem(branch, defaultItem);
        branchItem.setCustomPrice(customPrice);
        return branchMenuItemRepository.save(branchItem);
    }

    @Override
    public BranchMenuItem resetCustomPrice(String branchId, String defaultMenuItemId) {
        Branch branch = tenantService.requireBranch(Ids.require(branchId, "branchId"));
        DefaultMenuItem defaultItem = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());

        BranchMenuItem branchItem = getOrCreateBranchItem(branch, defaultItem);
        branchItem.setCustomPrice(null);
        return branchMenuItemRepository.save(branchItem);
    }

    @Override
    public BranchMenuItem updateHidden(String branchId, String defaultMenuItemId, boolean hidden) {
        Branch branch = requireBranchWithKitchen(branchId);
        DefaultMenuItem defaultItem = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());

        BranchMenuItem branchItem = getOrCreateBranchItem(branch, defaultItem);
        branchItem.setHidden(hidden);
        branchItem = branchMenuItemRepository.save(branchItem);

        realtimePublisher.publishMenuStatusChange(branch.getRestaurantId(), branch.getId(), defaultItem, null, hidden);
        return branchItem;
    }

    @Override
    public BranchMenuItemSoldOut updateSoldOut(String branchId, String defaultMenuItemId, boolean isSoldOut) {
        Branch branch = requireBranchWithKitchen(branchId);
        DefaultMenuItem defaultItem = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());

        MenuBusinessDay.Window todayWindow = MenuBusinessDay.today();

        List<BranchMenuItemSoldOut> existing = soldOutRepository.findAllForDay(
                new ObjectId(branch.getId()), new ObjectId(defaultItem.getId()),
                todayWindow.start(), todayWindow.end());
        BranchMenuItemSoldOut record;
        if (existing.isEmpty()) {
            BranchMenuItemSoldOut created = new BranchMenuItemSoldOut();
            created.setBranchId(branch.getId());
            created.setDefaultMenuItemId(defaultItem.getId());
            created.setBusinessDay(todayWindow.start());
            created.setIsSoldOut(isSoldOut);
            record = soldOutRepository.save(created);
        } else {
            existing.forEach(item -> item.setIsSoldOut(isSoldOut));
            record = soldOutRepository.saveAll(existing).get(0);
        }

        realtimePublisher.publishMenuStatusChange(branch.getRestaurantId(), branch.getId(), defaultItem, isSoldOut, null);
        return record;
    }

    /** Cho phep ca OWNER/MANAGER/STAFF va KDS (Scope.KITCHEN) cua dung chi nhanh thao tac menu/sold-out. */
    private Branch requireBranchWithKitchen(String branchId) {
        return tenantService.requireBranchForUser(CurrentUser.require(), Ids.require(branchId, "branchId"));
    }

    private BranchMenuItem getOrCreateBranchItem(Branch branch, DefaultMenuItem defaultItem) {
        return branchMenuItemRepository
                .findByRestaurantIdAndBranchIdAndDefaultMenuItemId(
                        branch.getRestaurantId(), branch.getId(), defaultItem.getId())
                .orElseGet(() -> {
                    BranchMenuItem created = new BranchMenuItem();
                    created.setRestaurantId(branch.getRestaurantId());
                    created.setBranchId(branch.getId());
                    created.setDefaultMenuItemId(defaultItem.getId());
                    created.setHidden(false);
                    return created;
                });
    }

    private DefaultMenuItem requireOwnedItem(String defaultMenuItemId, String restaurantId) {
        String validId = Ids.require(defaultMenuItemId, "defaultMenuItemId");
        return defaultMenuItemRepository.findByIdAndRestaurantIdAndIsDeletedNot(validId, restaurantId, true)
                .orElseThrow(() -> ApiException.notFound("MENU_ITEM_NOT_FOUND", "Menu Item not found"));
    }
}
