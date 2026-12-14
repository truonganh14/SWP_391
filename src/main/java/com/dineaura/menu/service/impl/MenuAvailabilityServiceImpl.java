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
import com.dineaura.menu.service.MenuAvailabilityService;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * WF3-6 (BR-15) & WF3-7 (BR-16): Shared menu availability & pricing resolver consumed by both WF3 and WF4.
 */
@Service
@RequiredArgsConstructor
public class MenuAvailabilityServiceImpl implements MenuAvailabilityService {
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final RestaurantRepository restaurantRepository;
    private final DefaultMenuItemRepository defaultMenuItemRepository;
    private final BranchMenuItemRepository branchMenuItemRepository;
    private final BranchMenuItemSoldOutRepository soldOutRepository;
    private final CategoryRepository categoryRepository;

    @Override
    public List<MenuItemView> branchMenu(String restaurantId, String branchId, boolean customerView, MenuFilter f) {
        MenuFilter filter = f == null ? MenuFilter.NONE : f;
        double defaultTaxRate = restaurantRepository.findById(restaurantId)
                .map(Restaurant::defaultTaxRate).orElse(10d);

        List<DefaultMenuItem> items = defaultMenuItemRepository
                .findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(restaurantId, true).stream()
                .filter(i -> filter.categoryId() == null || filter.categoryId().equals(i.getCategoryId()))
                .filter(i -> filter.isVegetarian() == null || filter.isVegetarian().equals(Boolean.TRUE.equals(i.getIsVegetarian())))
                .filter(i -> MenuItemMapper.matchesSearch(i, filter.search()))
                .toList();

        Map<String, BranchMenuItem> branchItems = branchMenuItemRepository.findByBranchId(branchId).stream()
                .collect(Collectors.toMap(BranchMenuItem::getDefaultMenuItemId, Function.identity(), (a, b) -> a));
        Set<String> soldOut = soldOutToday(branchId);
        Map<String, Category> categories = categoryRepository.findAllById(
                        items.stream().map(DefaultMenuItem::getCategoryId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Category::getId, Function.identity()));

        return items.stream()
                .map(i -> {
                    BranchMenuItem b = branchItems.get(i.getId());
                    if (b == null) return null;
                    boolean hidden = Boolean.TRUE.equals(b.getHidden());
                    if (customerView && hidden) return null;
                    double price = resolveEffectivePrice(i, b);
                    if (filter.minPrice() != null && price < filter.minPrice()) return null;
                    if (filter.maxPrice() != null && price > filter.maxPrice()) return null;
                    Category c = categories.get(i.getCategoryId());
                    // BR-15: Khach chi thay mon thuoc danh muc dang hoat dong.
                    if (customerView && c != null && !c.active()) return null;
                    return MenuItemMapper.toBranchMenuView(i, b, c, price, defaultTaxRate, hidden, soldOut.contains(i.getId()));
                })
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    public Set<String> soldOutToday(String branchId) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Instant from = today.atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant to = today.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        return soldOutRepository
                .findSoldOutBetween(new ObjectId(branchId), from, to)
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
        if (item.isSoldOut()) {
            throw ApiException.badRequest("MENU_ITEM_SOLD_OUT", "Menu item " + item.name() + " is sold out");
        }
        return item;
    }
}
