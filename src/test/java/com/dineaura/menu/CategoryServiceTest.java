package com.dineaura.menu;

import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.menu.service.impl.CategoryServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {
    @Mock CategoryRepository categoryRepository;
    @Mock DefaultMenuItemRepository defaultMenuItemRepository;
    @Mock TenantService tenantService;

    @InjectMocks CategoryServiceImpl categoryService;

    private static final String REST_ID = "65f000000000000000000001";
    private static final String CAT_ID = "65f000000000000000000010";

    @Test
    void createAndToggleActive() {
        when(tenantService.getCurrentRestaurantId()).thenReturn(REST_ID);
        when(categoryRepository.existsByRestaurantIdAndNameIgnoreCase(REST_ID, "Món chính")).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> {
            Category c = inv.getArgument(0);
            if (c.getId() == null) c.setId(CAT_ID);
            return c;
        });

        Category created = categoryService.create("  Món chính ", null);
        assertThat(created.getName()).isEqualTo("Món chính");
        assertThat(created.active()).isTrue();

        when(categoryRepository.findByIdAndRestaurantId(CAT_ID, REST_ID)).thenReturn(Optional.of(created));
        Category deactivated = categoryService.setActive(CAT_ID, false);
        assertThat(deactivated.active()).isFalse();
    }

    @Test
    void deleteBlockedWhenCategoryHasItems() {
        Category cat = new Category();
        cat.setId(CAT_ID);
        cat.setRestaurantId(REST_ID);
        cat.setName("Đồ uống");

        when(tenantService.getCurrentRestaurantId()).thenReturn(REST_ID);
        when(categoryRepository.findByIdAndRestaurantId(CAT_ID, REST_ID)).thenReturn(Optional.of(cat));
        when(defaultMenuItemRepository.countByCategoryIdAndRestaurantIdAndIsDeletedNot(CAT_ID, REST_ID, true))
                .thenReturn(2L);

        assertThatThrownBy(() -> categoryService.delete(CAT_ID))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("CATEGORY_HAS_MENU_ITEMS");
        verify(categoryRepository, never()).delete(any());
    }
}
