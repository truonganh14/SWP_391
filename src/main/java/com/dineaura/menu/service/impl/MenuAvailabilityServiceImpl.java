package com.dineaura.menu.service.impl;

import com.dineaura.common.ApiException;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.BranchMenuItem;
import com.dineaura.menu.BranchMenuItemRepository;
import com.dineaura.menu.BranchMenuItemSoldOut;
import com.dineaura.menu.BranchMenuItemSoldOutRepository;
import com.dineaura.menu.Category;
import com.dineaura.menu.CategoryRepository;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.menu.DefaultMenuItemRepository;
import com.dineaura.menu.dto.MenuFilter;
import com.dineaura.menu.mapper.MenuItemMapper;
import com.dineaura.menu.repository.MenuQuotaRepository;
import com.dineaura.menu.repository.MenuQuotaRepository.SoldCounts;
import com.dineaura.menu.service.MenuAvailabilityService;
import com.dineaura.menu.service.MenuBusinessDay;
import com.dineaura.menu.service.MenuRealtimePublisher;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * WF3-6 (BR-15) & WF3-7 (BR-16) & Menu Serving Quotas:
 * Shared menu availability, serving quota auto-hide, and pricing resolver consumed by WF3 and WF4.
 */
@Service
public class MenuAvailabilityServiceImpl implements MenuAvailabilityService {
    private final RestaurantRepository restaurantRepository;
    private final DefaultMenuItemRepository defaultMenuItemRepository;
    private final BranchMenuItemRepository branchMenuItemRepository;
    private final BranchMenuItemSoldOutRepository soldOutRepository;
    private final CategoryRepository categoryRepository;
    private final MenuQuotaRepository menuQuotaRepository;
    private final MenuRealtimePublisher realtimePublisher;

    @Autowired
    public MenuAvailabilityServiceImpl(
            RestaurantRepository restaurantRepository,
            DefaultMenuItemRepository defaultMenuItemRepository,
            BranchMenuItemRepository branchMenuItemRepository,
            BranchMenuItemSoldOutRepository soldOutRepository,
            CategoryRepository categoryRepository,
            MenuQuotaRepository menuQuotaRepository,
            MenuRealtimePublisher realtimePublisher) {
        this.restaurantRepository = restaurantRepository;
        this.defaultMenuItemRepository = defaultMenuItemRepository;
        this.branchMenuItemRepository = branchMenuItemRepository;
        this.soldOutRepository = soldOutRepository;
        this.categoryRepository = categoryRepository;
        this.menuQuotaRepository = menuQuotaRepository;
        this.realtimePublisher = realtimePublisher;
    }

    /** Backward-compatible constructor for existing unit tests that do not test quota tracking. */
    public MenuAvailabilityServiceImpl(
            RestaurantRepository restaurantRepository,
            DefaultMenuItemRepository defaultMenuItemRepository,
            BranchMenuItemRepository branchMenuItemRepository,
            BranchMenuItemSoldOutRepository soldOutRepository,
            CategoryRepository categoryRepository) {
        this(restaurantRepository, defaultMenuItemRepository, branchMenuItemRepository,
                soldOutRepository, categoryRepository, null, null);
    }

    @Override
    public List<MenuItemView> branchMenu(String restaurantId, String branchId, boolean customerView, MenuFilter f) {
        MenuFilter filter = f == null ? MenuFilter.NONE : f;
        Restaurant restaurant = restaurantRepository.findById(restaurantId).orElse(null);
        double defaultTaxRate = restaurant != null ? restaurant.defaultTaxRate() : 10d;
        ZoneId zone = resolveZone(restaurant);

        List<DefaultMenuItem> items = defaultMenuItemRepository
                .findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(restaurantId, true).stream()
                .filter(i -> filter.categoryId() == null || filter.categoryId().equals(i.getCategoryId()))
                .filter(i -> filter.isVegetarian() == null || filter.isVegetarian().equals(Boolean.TRUE.equals(i.getIsVegetarian())))
                .filter(i -> MenuItemMapper.matchesSearch(i, filter.search()))
                .toList();

        Map<String, BranchMenuItem> branchItems = branchMenuItemRepository.findByBranchId(branchId).stream()
                .collect(Collectors.toMap(BranchMenuItem::getDefaultMenuItemId, Function.identity(), (a, b) -> a));
        Set<String> soldOut = soldOutToday(branchId);
        Map<String, SoldCounts> soldByItem = loadSoldCounts(branchId, branchItems.values(), zone);
        Map<String, Category> categories = categoryRepository.findAllById(
                        items.stream().map(DefaultMenuItem::getCategoryId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Category::getId, Function.identity()));

        return items.stream()
                .map(i -> {
                    BranchMenuItem b = branchItems.get(i.getId());
                    if (b == null) return null;
                    boolean hidden = Boolean.TRUE.equals(b.getHidden());
                    SoldCounts sold = soldByItem.getOrDefault(i.getId(), SoldCounts.ZERO);
                    Integer remaining = computeRemainingServings(b, sold);
                    boolean quotaExhausted = remaining != null && remaining <= 0;

                    // Option 1: auto-hide on customer menu when serving quota is exhausted (manual sold-out keeps BR3-7).
                    if (customerView && (hidden || quotaExhausted)) return null;

                    double price = resolveEffectivePrice(i, b);
                    if (filter.minPrice() != null && price < filter.minPrice()) return null;
                    if (filter.maxPrice() != null && price > filter.maxPrice()) return null;
                    Category c = categories.get(i.getCategoryId());
                    // BR-15: Khach chi thay mon thuoc danh muc dang hoat dong.
                    if (customerView && c != null && !c.active()) return null;
                    return MenuItemMapper.toBranchMenuView(
                            i, b, c, price, defaultTaxRate, hidden, soldOut.contains(i.getId()),
                            sold.day(), sold.week(), sold.month(), remaining, quotaExhausted);
                })
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    public Set<String> soldOutToday(String branchId) {
        MenuBusinessDay.Window todayWindow = MenuBusinessDay.today();
        return soldOutRepository
                .findSoldOutBetween(new ObjectId(branchId), todayWindow.start(), todayWindow.end())
                .stream().map(BranchMenuItemSoldOut::getDefaultMenuItemId).collect(Collectors.toSet());
    }

    @Override
    public double resolveEffectivePrice(DefaultMenuItem item, BranchMenuItem branchOverride) {
        if (branchOverride != null && branchOverride.getCustomPrice() != null) {
            return branchOverride.getCustomPrice();
        }
        return item.getBasePrice() == null ? 0d : item.getBasePrice();
    }

    @Override
    public MenuItemView checkOrderableItem(String restaurantId, String branchId, String defaultMenuItemId) {
        MenuItemView item = branchMenu(restaurantId, branchId, true, MenuFilter.NONE).stream()
                .filter(m -> m.id().equals(defaultMenuItemId))
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("MENU_ITEM_NOT_FOUND", "Menu item not found"));
        if (item.isSoldOut() || item.quotaExhausted()) {
            throw ApiException.badRequest("MENU_ITEM_SOLD_OUT", "Menu item " + item.name() + " is sold out");
        }
        return item;
    }

    @Override
    public void notifyQuotaStatus(String restaurantId, String branchId, Set<String> menuItemIds) {
        if (realtimePublisher == null || menuQuotaRepository == null
                || menuItemIds == null || menuItemIds.isEmpty()) {
            return;
        }
        List<BranchMenuItem> assigned = branchMenuItemRepository.findByBranchId(branchId).stream()
                .filter(b -> menuItemIds.contains(b.getDefaultMenuItemId()) && hasAnyQuota(b))
                .toList();
        if (assigned.isEmpty()) {
            return;
        }
        Restaurant restaurant = restaurantRepository.findById(restaurantId).orElse(null);
        ZoneId zone = resolveZone(restaurant);
        Map<String, SoldCounts> soldByItem = loadSoldCounts(branchId, assigned, zone);
        Map<String, DefaultMenuItem> defaults = defaultMenuItemRepository.findAllById(
                        assigned.stream().map(BranchMenuItem::getDefaultMenuItemId).toList())
                .stream().collect(Collectors.toMap(DefaultMenuItem::getId, Function.identity()));

        for (BranchMenuItem b : assigned) {
            DefaultMenuItem def = defaults.get(b.getDefaultMenuItemId());
            if (def == null) continue;
            SoldCounts sold = soldByItem.getOrDefault(def.getId(), SoldCounts.ZERO);
            Integer remaining = computeRemainingServings(b, sold);
            boolean exhausted = remaining != null && remaining <= 0;
            boolean effectiveHidden = Boolean.TRUE.equals(b.getHidden()) || exhausted;
            realtimePublisher.publishMenuStatusChange(restaurantId, branchId, def, null, effectiveHidden);
        }
    }

    public static Integer computeRemainingServings(BranchMenuItem b, SoldCounts sold) {
        if (b == null || !hasAnyQuota(b)) {
            return null;
        }
        SoldCounts counts = sold == null ? SoldCounts.ZERO : sold;
        Integer minRemaining = null;
        if (b.getDailyQuota() != null) {
            minRemaining = Math.max(0, b.getDailyQuota() - counts.day());
        }
        if (b.getWeeklyQuota() != null) {
            int rem = Math.max(0, b.getWeeklyQuota() - counts.week());
            minRemaining = minRemaining == null ? rem : Math.min(minRemaining, rem);
        }
        if (b.getMonthlyQuota() != null) {
            int rem = Math.max(0, b.getMonthlyQuota() - counts.month());
            minRemaining = minRemaining == null ? rem : Math.min(minRemaining, rem);
        }
        return minRemaining;
    }

    private static boolean hasAnyQuota(BranchMenuItem b) {
        return b.getDailyQuota() != null || b.getWeeklyQuota() != null || b.getMonthlyQuota() != null;
    }

    private Map<String, SoldCounts> loadSoldCounts(String branchId,
                                                   Iterable<BranchMenuItem> branchItems,
                                                   ZoneId zone) {
        if (menuQuotaRepository == null) {
            return Map.of();
        }
        boolean anyQuota = false;
        for (BranchMenuItem b : branchItems) {
            if (hasAnyQuota(b)) {
                anyQuota = true;
                break;
            }
        }
        if (!anyQuota) {
            return Map.of();
        }
        MenuBusinessDay.Window day = MenuBusinessDay.today(zone);
        MenuBusinessDay.Window week = MenuBusinessDay.currentWeek(zone);
        MenuBusinessDay.Window month = MenuBusinessDay.currentMonth(zone);
        Instant rangeEnd = day.end();
        if (week.end().isAfter(rangeEnd)) rangeEnd = week.end();
        if (month.end().isAfter(rangeEnd)) rangeEnd = month.end();
        return menuQuotaRepository.soldCountsForBranch(branchId, day.start(), week.start(), month.start(), rangeEnd);
    }

    private static ZoneId resolveZone(Restaurant restaurant) {
        if (restaurant == null || restaurant.getSettings() == null || restaurant.getSettings().getTimezone() == null) {
            return MenuBusinessDay.DEFAULT_ZONE;
        }
        try {
            return ZoneId.of(restaurant.getSettings().getTimezone().trim());
        } catch (DateTimeException ignored) {
            return MenuBusinessDay.DEFAULT_ZONE;
        }
    }
}
