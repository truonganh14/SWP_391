package com.dineaura.customer;

import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.inventory.InventoryService;
import com.dineaura.menu.service.MenuAvailabilityService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** BR5-38: menu khach gioi han so suat theo kho; kho het phan thi hien "Het mon" thay vi an mon. */
class CustomerMenuStockTest {
    private final MenuAvailabilityService availability = mock(MenuAvailabilityService.class);
    private final InventoryService inventory = mock(InventoryService.class);
    private final CustomerMenuService service = new CustomerMenuService(availability, inventory);

    private static MenuItemView dish(String id, Integer remaining) {
        return new MenuItemView(id, "r", id, "", List.of(), List.of(), List.of(), false, 1d, 1d, 0d, null, "bm", false,
                false, false, null, null, null, null, null, 0, 0, 0, remaining, false);
    }

    @Test
    void customerMenuTakesTheSmallerOfQuotaAndStockAndMarksEmptyDishesSoldOut() {
        when(availability.branchMenu(any(), any(), anyBoolean(), any()))
                .thenReturn(List.of(dish("quota", 10), dish("noQuota", null), dish("empty", 4), dish("noRecipe", 7)));
        when(inventory.portionsLeft("r", "b")).thenReturn(Map.of("quota", 3, "noQuota", 6, "empty", 0));

        Map<String, MenuItemView> menu = service.branchMenu("r", "b", true, CustomerMenuService.Filter.NONE).stream()
                .collect(java.util.stream.Collectors.toMap(MenuItemView::id, m -> m));

        assertThat(menu.get("quota").remainingServings()).isEqualTo(3);
        assertThat(menu.get("noQuota").remainingServings()).isEqualTo(6);
        assertThat(menu.get("empty").isSoldOut()).isTrue();
        assertThat(menu.get("empty").remainingServings()).isZero();
        assertThat(menu.get("noRecipe").remainingServings()).isEqualTo(7);
        assertThat(menu.get("noRecipe").isSoldOut()).isFalse();
    }

    @Test
    void staffMenuIsNotLimitedByStock() {
        when(availability.branchMenu(any(), any(), anyBoolean(), any())).thenReturn(List.of(dish("a", null)));
        assertThat(service.branchMenu("r", "b", false, CustomerMenuService.Filter.NONE).get(0).remainingServings()).isNull();
        verifyNoInteractions(inventory);
    }
}
