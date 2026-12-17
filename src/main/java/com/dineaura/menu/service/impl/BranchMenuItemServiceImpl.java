package com.dineaura.menu.service.impl;

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchMutationLock;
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
import com.dineaura.menu.dto.DefaultMenuItemResponse;
import com.dineaura.menu.dto.MenuFilter;
import com.dineaura.menu.mapper.MenuItemMapper;
import com.dineaura.menu.service.BranchMenuItemService;
import com.dineaura.menu.service.MenuAvailabilityService;
import com.dineaura.menu.service.MenuBusinessDay;
import com.dineaura.menu.service.MenuRealtimePublisher;
import com.dineaura.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * WF3-8 & WF3-10: Implements branch menu assignment, pricing, hide/show toggle, and realtime KDS sold-out state.
 * Tenant isolation is enforced through shared TenantService.requireBranch(branchId).
 */
@Service
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class BranchMenuItemServiceImpl implements BranchMenuItemService {
    private final MenuAvailabilityService menuAvailabilityService;
    private final DefaultMenuItemRepository defaultMenuItemRepository;
    private final BranchMenuItemRepository branchMenuItemRepository;
    private final BranchMenuItemSoldOutRepository soldOutRepository;
    private final TenantService tenantService;
    private final MenuRealtimePublisher realtimePublisher;
    private final BranchMutationLock mutations;
    private final AuditLogWriter auditLogs;

    public BranchMenuItemServiceImpl(MenuAvailabilityService menuAvailabilityService,
                                     DefaultMenuItemRepository defaultMenuItemRepository,
                                     BranchMenuItemRepository branchMenuItemRepository,
                                     BranchMenuItemSoldOutRepository soldOutRepository,
                                     TenantService tenantService, MenuRealtimePublisher realtimePublisher,
                                     BranchMutationLock mutations) {
        this(menuAvailabilityService, defaultMenuItemRepository, branchMenuItemRepository, soldOutRepository,
                tenantService, realtimePublisher, mutations, new AuditLogWriter(null));
    }

    @Override
    public List<MenuItemView> listBranchMenu(String branchId, MenuFilter filter) {
        Branch branch = requireBranchWithKitchen(branchId);
        return menuAvailabilityService.branchMenu(
                branch.getRestaurantId(), branch.getId(), false, filter == null ? MenuFilter.NONE : filter);
    }

    @Override
    public List<DefaultMenuItemResponse> listUnassigned(String branchId) {
        Branch branch = tenantService.requireBranch(Ids.require(branchId, "branchId"));
        var assignedIds = branchMenuItemRepository.findByBranchId(branch.getId()).stream()
                .map(BranchMenuItem::getDefaultMenuItemId).collect(Collectors.toSet());
        return defaultMenuItemRepository
                .findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(branch.getRestaurantId(), true).stream()
                .filter(item -> !assignedIds.contains(item.getId()))
                .map(item -> MenuItemMapper.toResponse(item, null))
                .toList();
    }

    @Override
    public BranchMenuItem assignItem(String branchId, String defaultMenuItemId, Double customPrice) {
        requireValidPrice(customPrice);
        Branch branch = tenantService.requireBranch(Ids.require(branchId, "branchId"));
        BranchMenuItem saved;
        DefaultMenuItem item;
        try (var lease = mutations.acquire(branch.getRestaurantId())) {
            branch = tenantService.requireBranch(branch.getId());
            item = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());
            if (!Boolean.TRUE.equals(item.getIsActive())) {
                throw ApiException.badRequest("MENU_ITEM_INACTIVE", "Món này đã ngừng bán trong menu gốc.");
            }
            if (findBranchItem(branch, item).isPresent()) {
                throw ApiException.conflict("MENU_ITEM_ALREADY_ASSIGNED", "Món này đã được gán cho chi nhánh.");
            }
            BranchMenuItem assignment = new BranchMenuItem();
            assignment.setRestaurantId(branch.getRestaurantId());
            assignment.setBranchId(branch.getId());
            assignment.setDefaultMenuItemId(item.getId());
            assignment.setCustomPrice(customPrice);
            lease.checkpoint();
            saved = branchMenuItemRepository.insert(assignment);
        }
        realtimePublisher.publishMenuStatusChange(branch.getRestaurantId(), branch.getId(), item, null, false);
        auditLogs.record(tenantService.currentContext(), branch, "menu", "MENU_ITEM_ASSIGNED",
                "Thêm món " + item.getName() + " vào thực đơn chi nhánh.", "menu_item", item.getId(), item.getName(),
                Map.of(), snapshot("Tên món", item.getName(), "Giá riêng", customPrice));
        return saved;
    }

    @Override
    public BranchMenuItem updateCustomPrice(String branchId, String defaultMenuItemId, Double customPrice) {
        requireValidPrice(customPrice);
        Branch branch = tenantService.requireBranch(Ids.require(branchId, "branchId"));
        DefaultMenuItem defaultItem = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());

        return setPrice(branch, defaultItem, customPrice);
    }

    @Override
    public BranchMenuItem resetCustomPrice(String branchId, String defaultMenuItemId) {
        Branch branch = tenantService.requireBranch(Ids.require(branchId, "branchId"));
        DefaultMenuItem defaultItem = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());

        return setPrice(branch, defaultItem, null);
    }

    private BranchMenuItem setPrice(Branch branch, DefaultMenuItem item, Double price) {
        BranchMenuItem saved;
        Double previousPrice;
        try (var lease = mutations.acquire(branch.getRestaurantId())) {
            BranchMenuItem branchItem = requireAssignedItem(branch, item);
            previousPrice = branchItem.getCustomPrice();
            branchItem.setCustomPrice(price);
            lease.checkpoint();
            saved = branchMenuItemRepository.save(branchItem);
        }
        realtimePublisher.publishMenuStatusChange(branch.getRestaurantId(), branch.getId(), item, null, null);
        auditLogs.record(tenantService.currentContext(), branch, "menu", "MENU_ITEM_PRICE_UPDATED",
                price == null ? "Đặt lại giá mặc định cho món " + item.getName() + "." : "Cập nhật giá món " + item.getName() + " tại chi nhánh.",
                "menu_item", item.getId(), item.getName(), snapshot("Giá riêng", previousPrice), snapshot("Giá riêng", price));
        return saved;
    }

    @Override
    public BranchMenuItem updateHidden(String branchId, String defaultMenuItemId, boolean hidden) {
        Branch branch = requireBranchWithKitchen(branchId);
        DefaultMenuItem defaultItem = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());

        BranchMenuItem branchItem;
        Boolean previousHidden;
        try (var lease = mutations.acquire(branch.getRestaurantId())) {
            branchItem = requireAssignedItem(branch, defaultItem);
            previousHidden = branchItem.getHidden();
            branchItem.setHidden(hidden);
            lease.checkpoint();
            branchItem = branchMenuItemRepository.save(branchItem);
        }

        realtimePublisher.publishMenuStatusChange(branch.getRestaurantId(), branch.getId(), defaultItem, null, hidden);
        auditLogs.record(tenantService.currentContext(), branch, "menu", "MENU_ITEM_VISIBILITY_UPDATED",
                (hidden ? "Ẩn" : "Hiện") + " món " + defaultItem.getName() + " tại chi nhánh.", "menu_item",
                defaultItem.getId(), defaultItem.getName(), snapshot("Ẩn khỏi menu", previousHidden), snapshot("Ẩn khỏi menu", hidden));
        return branchItem;
    }

    @Override
    public BranchMenuItem updateQuota(String branchId, String defaultMenuItemId,
                                      Integer dailyQuota, Integer weeklyQuota, Integer monthlyQuota) {
        requireValidQuota(dailyQuota, weeklyQuota, monthlyQuota);
        Branch branch = tenantService.requireBranch(Ids.require(branchId, "branchId"));
        DefaultMenuItem defaultItem = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());

        BranchMenuItem saved;
        try (var lease = mutations.acquire(branch.getRestaurantId())) {
            BranchMenuItem branchItem = requireAssignedItem(branch, defaultItem);
            branchItem.setDailyQuota(dailyQuota);
            branchItem.setWeeklyQuota(weeklyQuota);
            branchItem.setMonthlyQuota(monthlyQuota);
            lease.checkpoint();
            saved = branchMenuItemRepository.save(branchItem);
        }
        realtimePublisher.publishMenuStatusChange(
                branch.getRestaurantId(), branch.getId(), defaultItem, null, Boolean.TRUE.equals(saved.getHidden()));
        return saved;
    }

    private static void requireValidQuota(Integer dailyQuota, Integer weeklyQuota, Integer monthlyQuota) {
        if ((dailyQuota != null && dailyQuota <= 0)
                || (weeklyQuota != null && weeklyQuota <= 0)
                || (monthlyQuota != null && monthlyQuota <= 0)) {
            throw ApiException.badRequest("INVALID_MENU_QUOTA", "Định mức suất bán phải là số nguyên lớn hơn 0.");
        }
        if (dailyQuota != null && weeklyQuota != null && dailyQuota > weeklyQuota) {
            throw ApiException.badRequest("INVALID_MENU_QUOTA", "Định mức ngày không được lớn hơn định mức tuần.");
        }
        if (weeklyQuota != null && monthlyQuota != null && weeklyQuota > monthlyQuota) {
            throw ApiException.badRequest("INVALID_MENU_QUOTA", "Định mức tuần không được lớn hơn định mức tháng.");
        }
        if (dailyQuota != null && monthlyQuota != null && dailyQuota > monthlyQuota) {
            throw ApiException.badRequest("INVALID_MENU_QUOTA", "Định mức ngày không được lớn hơn định mức tháng.");
        }
    }

    @Override
    public BranchMenuItemSoldOut updateSoldOut(String branchId, String defaultMenuItemId, boolean isSoldOut) {
        return saveStatus(branchId, defaultMenuItemId, isSoldOut, "MANUAL");
    }

    @Override
    public void updateInventoryStatus(String branchId, String defaultMenuItemId, boolean soldOut) {
        Branch branch = requireBranchWithKitchen(branchId);
        if (branchMenuItemRepository.findByRestaurantIdAndBranchIdAndDefaultMenuItemId(
                branch.getRestaurantId(), branchId, defaultMenuItemId).isEmpty()) return;
        saveStatus(branchId, defaultMenuItemId, soldOut, "INVENTORY");
    }

    private BranchMenuItemSoldOut saveStatus(String branchId, String defaultMenuItemId,
                                              boolean isSoldOut, String source) {
        Branch branch = requireBranchWithKitchen(branchId);
        DefaultMenuItem defaultItem = requireOwnedItem(defaultMenuItemId, branch.getRestaurantId());

        BranchMenuItemSoldOut record;
        boolean wasSoldOut;
        try (var lease = mutations.acquire(branch.getRestaurantId())) {
            requireAssignedItem(branch, defaultItem);
            MenuBusinessDay.Window todayWindow = MenuBusinessDay.today();
            List<BranchMenuItemSoldOut> existing = soldOutRepository.findAllForDay(
                    new ObjectId(branch.getId()), new ObjectId(defaultItem.getId()),
                    todayWindow.start(), todayWindow.end());
            wasSoldOut = existing.stream().anyMatch(value -> Boolean.TRUE.equals(value.getIsSoldOut()));
            if ("INVENTORY".equals(source)) {
                if (wasSoldOut == isSoldOut) return null;
                for (BranchMenuItemSoldOut row : existing) {
                    if (Boolean.TRUE.equals(row.getIsSoldOut()) && !source.equals(row.getSource())) return null;
                }
            }

            lease.checkpoint();
            if (existing.isEmpty()) {
                BranchMenuItemSoldOut created = new BranchMenuItemSoldOut();
                created.setBranchId(branch.getId());
                created.setDefaultMenuItemId(defaultItem.getId());
                created.setBusinessDay(todayWindow.start());
                created.setIsSoldOut(isSoldOut);
                created.setSource(source);
                record = soldOutRepository.save(created);
            } else {
                for (BranchMenuItemSoldOut row : existing) {
                    row.setIsSoldOut(isSoldOut);
                    row.setSource(source);
                }
                record = soldOutRepository.saveAll(existing).get(0);
            }
        }

        realtimePublisher.publishMenuStatusChange(branch.getRestaurantId(), branch.getId(), defaultItem, isSoldOut, null);
        var actor = "INVENTORY".equals(source) ? tenantService.resolveContextForUser(CurrentUser.require())
                : tenantService.currentContext();
        auditLogs.record(actor, branch, "menu", "MENU_ITEM_SOLD_OUT_UPDATED",
                (isSoldOut ? "Báo hết món " : "Báo còn món ") + defaultItem.getName() + ".", "menu_item",
                defaultItem.getId(), defaultItem.getName(), snapshot("Hết món", wasSoldOut), snapshot("Hết món", isSoldOut));
        return record;
    }

    /** Cho phep ca OWNER/MANAGER/STAFF va KDS (Scope.KITCHEN) cua dung chi nhanh thao tac menu/sold-out. */
    private Branch requireBranchWithKitchen(String branchId) {
        return tenantService.requireBranchForUser(CurrentUser.require(), Ids.require(branchId, "branchId"));
    }

    private Optional<BranchMenuItem> findBranchItem(Branch branch, DefaultMenuItem defaultItem) {
        return branchMenuItemRepository
                .findByRestaurantIdAndBranchIdAndDefaultMenuItemId(
                        branch.getRestaurantId(), branch.getId(), defaultItem.getId());
    }

    private BranchMenuItem requireAssignedItem(Branch branch, DefaultMenuItem item) {
        return findBranchItem(branch, item)
                .orElseThrow(() -> ApiException.notFound("MENU_ITEM_NOT_ASSIGNED", "Món chưa được gán cho chi nhánh."));
    }

    private void requireValidPrice(Double price) {
        if (price == null || !Double.isFinite(price) || price <= 0) {
            throw ApiException.badRequest("INVALID_FIELDS", "Giá món tại chi nhánh phải lớn hơn 0.");
        }
    }

    private static Map<String, Object> snapshot(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }

    private DefaultMenuItem requireOwnedItem(String defaultMenuItemId, String restaurantId) {
        String validId = Ids.require(defaultMenuItemId, "defaultMenuItemId");
        return defaultMenuItemRepository.findByIdAndRestaurantIdAndIsDeletedNot(validId, restaurantId, true)
                .orElseThrow(() -> ApiException.notFound("MENU_ITEM_NOT_FOUND", "Menu Item not found"));
    }
}
