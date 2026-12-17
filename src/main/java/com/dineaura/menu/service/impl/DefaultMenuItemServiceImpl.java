package com.dineaura.menu.service.impl;

import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.common.PageResult;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.branch.BranchService;
import com.dineaura.menu.Category;
import com.dineaura.menu.CategoryRepository;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.menu.DefaultMenuItemRepository;
import com.dineaura.menu.dto.CreateDefaultMenuItemRequest;
import com.dineaura.menu.dto.DefaultMenuItemFilter;
import com.dineaura.menu.dto.DefaultMenuItemResponse;
import com.dineaura.menu.dto.UpdateDefaultMenuItemRequest;
import com.dineaura.menu.mapper.MenuItemMapper;
import com.dineaura.menu.service.DefaultMenuItemService;
import com.dineaura.menu.service.BranchMenuItemService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * WF3-3 (R002, BR-17): Default menu item CRUD without direct MongoTemplate usage (delegated to repository).
 */
@Service
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DefaultMenuItemServiceImpl implements DefaultMenuItemService {
    private final DefaultMenuItemRepository itemRepository;
    private final CategoryRepository categoryRepository;
    private final TenantService tenantService;
    private final BranchService branches;
    private final BranchMenuItemService branchMenuItems;

    public DefaultMenuItemServiceImpl(DefaultMenuItemRepository itemRepository, CategoryRepository categoryRepository,
                                      TenantService tenantService) {
        this(itemRepository, categoryRepository, tenantService, null, null);
    }

    @Override
    public PageResult<DefaultMenuItemResponse> list(DefaultMenuItemFilter f) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        String catId = Ids.blank(f.categoryId()) ? null : Ids.require(f.categoryId(), "categoryId");

        List<DefaultMenuItem> all = itemRepository.findNotDeletedByRestaurant(restaurantId);
        List<DefaultMenuItem> filtered = all.stream()
                .filter(i -> catId == null || catId.equals(i.getCategoryId()))
                .filter(i -> f.isActive() == null || f.isActive().equals(!Boolean.FALSE.equals(i.getIsActive())))
                .filter(i -> f.isVegetarian() == null || f.isVegetarian().equals(Boolean.TRUE.equals(i.getIsVegetarian())))
                .filter(i -> f.minPrice() == null || (i.getBasePrice() != null && i.getBasePrice() >= f.minPrice()))
                .filter(i -> f.maxPrice() == null || (i.getBasePrice() != null && i.getBasePrice() <= f.maxPrice()))
                .filter(i -> MenuItemMapper.matchesSearch(i, f.search()))
                .sorted(Comparator.comparing(DefaultMenuItem::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        int safePage = PageResult.safePage(f.page());
        int safeLimit = PageResult.safeLimit(f.limit());
        int fromIdx = Math.min((safePage - 1) * safeLimit, filtered.size());
        int toIdx = Math.min(fromIdx + safeLimit, filtered.size());
        List<DefaultMenuItem> paged = filtered.subList(fromIdx, toIdx);

        Map<String, Category> categories = categoryRepository.findAllById(
                        paged.stream().map(DefaultMenuItem::getCategoryId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Category::getId, Function.identity()));

        List<DefaultMenuItemResponse> responses = paged.stream()
                .map(i -> MenuItemMapper.toResponse(i, categories.get(i.getCategoryId())))
                .toList();
        return new PageResult<>(responses, filtered.size(), safePage, safeLimit);
    }

    @Override
    public DefaultMenuItemResponse getById(String id) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        DefaultMenuItem item = findOwned(id, restaurantId);
        Category category = item.getCategoryId() == null ? null
                : categoryRepository.findById(item.getCategoryId()).orElse(null);
        return MenuItemMapper.toResponse(item, category);
    }

    @Override
    public DefaultMenuItemResponse create(CreateDefaultMenuItemRequest req) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        validatePriceAndTax(req.basePrice(), req.customTaxRate());
        Category category = requireCategory(req.categoryId(), restaurantId);
        String trimmedName = req.name().trim();
        if (itemRepository.existsByRestaurantIdAndNameIgnoreCaseAndIsDeletedNot(restaurantId, trimmedName, true)) {
            throw ApiException.badRequest("DUPLICATE_DISH_NAME", "Duplicate dish name.");
        }

        DefaultMenuItem item = new DefaultMenuItem();
        item.setRestaurantId(restaurantId);
        item.setCategoryId(category.getId());
        item.setName(trimmedName);
        item.setDescription(req.description() == null ? "" : req.description().trim());
        item.setImages(MenuItemMapper.cleanUrls(req.images()));
        item.setBasePrice(req.basePrice());
        item.setTags(MenuItemMapper.cleanList(req.tags()));
        item.setIngredients(MenuItemMapper.cleanList(req.ingredients()));
        item.setIsVegetarian(Boolean.TRUE.equals(req.isVegetarian()));
        item.setCustomTaxRate(req.customTaxRate());
        item.setIsActive(true);
        item.setIsDeleted(false);

        item = itemRepository.save(item);
        if (branches != null && branchMenuItems != null) {
            for (var branch : branches.branchesWithAutoAssignedNewMenuItems()) {
                branchMenuItems.assignItem(branch.getId(), item.getId(), item.getBasePrice());
            }
        }
        return MenuItemMapper.toResponse(item, category);
    }

    @Override
    public DefaultMenuItemResponse update(String id, UpdateDefaultMenuItemRequest req) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        DefaultMenuItem item = findOwned(id, restaurantId);

        if (req.basePrice() != null) {
            validatePriceAndTax(req.basePrice(), req.customTaxRate());
            item.setBasePrice(req.basePrice());
        } else if (req.customTaxRate() != null) {
            validateTax(req.customTaxRate());
        }

        Category category = null;
        if (!Ids.blank(req.categoryId())) {
            category = requireCategory(req.categoryId(), restaurantId);
            item.setCategoryId(category.getId());
        } else if (item.getCategoryId() != null) {
            category = categoryRepository.findById(item.getCategoryId()).orElse(null);
        }

        if (req.name() != null && !req.name().isBlank()) {
            String trimmedName = req.name().trim();
            if (!trimmedName.equalsIgnoreCase(item.getName())
                    && itemRepository.existsByRestaurantIdAndNameIgnoreCaseAndIsDeletedNot(restaurantId, trimmedName, true)) {
                throw ApiException.badRequest("DUPLICATE_DISH_NAME", "Duplicate dish name.");
            }
            item.setName(trimmedName);
        }
        if (req.description() != null) {
            item.setDescription(req.description().trim());
        }
        if (req.images() != null) {
            item.setImages(MenuItemMapper.cleanUrls(req.images()));
        }
        if (req.tags() != null) {
            item.setTags(MenuItemMapper.cleanList(req.tags()));
        }
        if (req.ingredients() != null) {
            item.setIngredients(MenuItemMapper.cleanList(req.ingredients()));
        }
        if (req.isVegetarian() != null) {
            item.setIsVegetarian(req.isVegetarian());
        }
        if (Boolean.TRUE.equals(req.clearCustomTaxRate())) {
            item.setCustomTaxRate(null);
        } else if (req.customTaxRate() != null) {
            item.setCustomTaxRate(req.customTaxRate());
        }

        item = itemRepository.save(item);
        return MenuItemMapper.toResponse(item, category);
    }

    @Override
    public void setActive(String id, boolean active) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        DefaultMenuItem item = findOwned(id, restaurantId);
        item.setIsActive(active);
        itemRepository.save(item);
    }

    @Override
    public void delete(String id) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        DefaultMenuItem item = findOwned(id, restaurantId);
        item.setIsDeleted(true);
        itemRepository.save(item);
    }

    @Override
    public void deleteMany(List<String> rawIds) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        List<String> ids = rawIds.stream().map(id -> Ids.require(id, "id")).distinct().toList();
        List<DefaultMenuItem> items = itemRepository.findByIdInAndRestaurantIdAndIsDeletedNot(ids, restaurantId, true);
        if (items.isEmpty()) {
            throw ApiException.notFound("MENU_ITEM_NOT_FOUND", "Default menu items not found");
        }
        items.forEach(i -> i.setIsDeleted(true));
        itemRepository.saveAll(items);
    }

    private DefaultMenuItem findOwned(String id, String restaurantId) {
        String validId = Ids.require(id, "id");
        return itemRepository.findByIdAndRestaurantIdAndIsDeletedNot(validId, restaurantId, true)
                .orElseThrow(() -> ApiException.notFound("MENU_ITEM_NOT_FOUND", "Default menu item not found"));
    }

    private Category requireCategory(String categoryId, String restaurantId) {
        String validCatId = Ids.require(categoryId, "categoryId");
        return categoryRepository.findByIdAndRestaurantId(validCatId, restaurantId)
                .orElseThrow(() -> ApiException.notFound("CATEGORY_NOT_FOUND", "Category not found"));
    }

    /** BR-17: Gia mon goc phai lon hon 0; thue tuy chinh (neu co) trong khoang 0..100%. */
    private static void validatePriceAndTax(Double basePrice, Double customTaxRate) {
        if (basePrice == null || basePrice <= 0) {
            throw ApiException.badRequest("INVALID_FIELDS", "Gia mon an phai lon hon 0 (BR-17).");
        }
        validateTax(customTaxRate);
    }

    private static void validateTax(Double customTaxRate) {
        if (customTaxRate != null && (customTaxRate < 0 || customTaxRate > 100)) {
            throw ApiException.badRequest("INVALID_FIELDS", "Thue tuy chinh phai tu 0 den 100%.");
        }
    }
}
