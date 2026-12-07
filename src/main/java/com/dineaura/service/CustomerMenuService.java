package com.dineaura.service;

import com.dineaura.dto.response.MenuItemView;
import com.dineaura.model.BranchMenuItem;
import com.dineaura.model.BranchMenuItemSoldOut;
import com.dineaura.model.Category;
import com.dineaura.model.DefaultMenuItem;
import com.dineaura.model.Restaurant;
import com.dineaura.repository.BranchMenuItemRepository;
import com.dineaura.repository.BranchMenuItemSoldOutRepository;
import com.dineaura.repository.CategoryRepository;
import com.dineaura.repository.DefaultMenuItemRepository;
import com.dineaura.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Menu cua mot chi nhanh = mon goc cua nha hang + tuy chinh chi nhanh (gia rieng, an mon)
 * + trang thai het hang trong ngay. Port tu helper getBranchMenu cua backend cu.
 */
@Service
@RequiredArgsConstructor
public class CustomerMenuService {
    /** Ngay kinh doanh tinh theo gio Viet Nam. */
    static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final RestaurantRepository restaurantRepository;
    private final DefaultMenuItemRepository defaultMenuItemRepository;
    private final BranchMenuItemRepository branchMenuItemRepository;
    private final BranchMenuItemSoldOutRepository soldOutRepository;
    private final CategoryRepository categoryRepository;

    public record Filter(String search, String categoryId, Boolean isVegetarian, Double minPrice, Double maxPrice) {
        public static final Filter NONE = new Filter(null, null, null, null, null);
    }

    /**
     * @param customerView true: an mon chi nhanh da "hidden" (gom ca mon het hang van hien, co co isSoldOut).
     */
    public List<MenuItemView> branchMenu(String restaurantId, String branchId, boolean customerView, Filter f) {
        double defaultTaxRate = restaurantRepository.findById(restaurantId)
                .map(Restaurant::defaultTaxRate).orElse(10d);

        List<DefaultMenuItem> items = defaultMenuItemRepository
                .findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(restaurantId, true).stream()
                .filter(i -> f.categoryId() == null || f.categoryId().equals(i.getCategoryId()))
                .filter(i -> f.isVegetarian() == null || f.isVegetarian().equals(Boolean.TRUE.equals(i.getIsVegetarian())))
                .filter(i -> matchesSearch(i, f.search()))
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
                    boolean hidden = b != null && Boolean.TRUE.equals(b.getHidden());
                    if (customerView && hidden) return null;
                    double price = b != null && b.getCustomPrice() != null ? b.getCustomPrice()
                            : (i.getBasePrice() == null ? 0 : i.getBasePrice());
                    if (f.minPrice() != null && price < f.minPrice()) return null;
                    if (f.maxPrice() != null && price > f.maxPrice()) return null;
                    Category c = categories.get(i.getCategoryId());
                    return new MenuItemView(i.getId(), i.getRestaurantId(), i.getName(), i.getDescription(),
                            i.getImages(), i.getTags(), i.getIngredients(), Boolean.TRUE.equals(i.getIsVegetarian()),
                            i.getBasePrice(), price,
                            i.getCustomTaxRate() != null ? i.getCustomTaxRate() : defaultTaxRate,
                            c == null ? null : new MenuItemView.CategoryRef(c.getId(), c.getName()),
                            b == null ? null : b.getId(), hidden, soldOut.contains(i.getId()),
                            i.getCreatedAt(), i.getUpdatedAt());
                })
                .filter(Objects::nonNull)
                .toList();
    }

    /** Id cac mon goc dang het hang hom nay o chi nhanh. */
    public Set<String> soldOutToday(String branchId) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Instant from = today.atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant to = today.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        return soldOutRepository
                .findSoldOutBetween(new ObjectId(branchId), from, to)
                .stream().map(BranchMenuItemSoldOut::getDefaultMenuItemId).collect(Collectors.toSet());
    }

    private static boolean matchesSearch(DefaultMenuItem i, String search) {
        if (search == null || search.isBlank()) return true;
        String q = search.trim().toLowerCase(Locale.ROOT);
        return contains(i.getName(), q) || contains(i.getDescription(), q)
                || (i.getTags() != null && i.getTags().stream().anyMatch(t -> contains(t, q)))
                || (i.getIngredients() != null && i.getIngredients().stream().anyMatch(t -> contains(t, q)));
    }

    private static boolean contains(String text, String q) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(q);
    }
}
