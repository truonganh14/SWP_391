package com.dineaura.menu.service.impl;

import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.menu.Category;
import com.dineaura.menu.CategoryRepository;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.menu.DefaultMenuItemRepository;
import com.dineaura.menu.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * WF3-2: Implements category CRUD and active toggle using shared TenantService isolation (WF1/S-08).
 */
@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {
    private final CategoryRepository categoryRepository;
    private final DefaultMenuItemRepository defaultMenuItemRepository;
    private final TenantService tenantService;

    @Override
    public List<Category> list() {
        String restaurantId = tenantService.getCurrentRestaurantId();
        return categoryRepository.findByRestaurantIdOrderByCreatedAtAsc(restaurantId);
    }

    @Override
    public Category create(String name, Boolean isActive) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw ApiException.badRequest("INVALID_FIELDS", "Ten danh muc khong duoc de trong.");
        }
        if (categoryRepository.existsByRestaurantIdAndNameIgnoreCase(restaurantId, trimmed)) {
            throw ApiException.conflict("NAME_EXISTED", "Ten danh muc da ton tai.");
        }
        Category category = new Category();
        category.setRestaurantId(restaurantId);
        category.setName(trimmed);
        category.setIsActive(isActive == null ? true : isActive);
        return categoryRepository.save(category);
    }

    @Override
    public Category update(String id, String name, Boolean isActive) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        Category category = findOwned(id, restaurantId);
        if (name != null && !name.isBlank()) {
            String trimmed = name.trim();
            if (!trimmed.equalsIgnoreCase(category.getName())
                    && categoryRepository.existsByRestaurantIdAndNameIgnoreCase(restaurantId, trimmed)) {
                throw ApiException.conflict("NAME_EXISTED", "Ten danh muc da ton tai.");
            }
            category.setName(trimmed);
        }
        if (isActive != null) {
            category.setIsActive(isActive);
        }
        return categoryRepository.save(category);
    }

    @Override
    public Category setActive(String id, boolean active) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        Category category = findOwned(id, restaurantId);
        category.setIsActive(active);
        return categoryRepository.save(category);
    }

    @Override
    public Category delete(String id) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        Category category = findOwned(id, restaurantId);
        long itemsCount = defaultMenuItemRepository
                .countByCategoryIdAndRestaurantIdAndIsDeletedNot(category.getId(), restaurantId, true);
        if (itemsCount > 0) {
            throw ApiException.badRequest("CATEGORY_HAS_MENU_ITEMS",
                    "Cannot delete category which has menu items");
        }
        categoryRepository.delete(category);
        return category;
    }

    @Override
    public void deleteMany(List<String> rawIds) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        List<String> ids = rawIds.stream().map(id -> Ids.require(id, "categoryId")).distinct().toList();
        List<Category> found = categoryRepository.findByIdInAndRestaurantId(ids, restaurantId);
        if (found.size() != ids.size()) {
            throw ApiException.notFound("CATEGORY_NOT_FOUND", "Some categories not found");
        }
        List<DefaultMenuItem> usedItems = defaultMenuItemRepository
                .findByRestaurantIdAndCategoryIdInAndIsDeletedNot(restaurantId, ids, true);
        if (!usedItems.isEmpty()) {
            throw ApiException.badRequest("CATEGORY_HAS_MENU_ITEMS",
                    "Cannot delete categories which contain menu items.");
        }
        categoryRepository.deleteAll(found);
    }

    private Category findOwned(String id, String restaurantId) {
        String validId = Ids.require(id, "categoryId");
        return categoryRepository.findByIdAndRestaurantId(validId, restaurantId)
                .orElseThrow(() -> ApiException.notFound("CATEGORY_NOT_FOUND", "Category not found"));
    }
}
