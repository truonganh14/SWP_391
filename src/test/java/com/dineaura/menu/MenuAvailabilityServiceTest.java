package com.dineaura.menu;

import com.dineaura.common.ApiException;
import com.dineaura.customer.CustomerMenuService;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.service.impl.MenuAvailabilityServiceImpl;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MenuAvailabilityServiceTest {
    @Mock RestaurantRepository restaurantRepository;
    @Mock DefaultMenuItemRepository defaultMenuItemRepository;
    @Mock BranchMenuItemRepository branchMenuItemRepository;
    @Mock BranchMenuItemSoldOutRepository soldOutRepository;
    @Mock CategoryRepository categoryRepository;

    private MenuAvailabilityServiceImpl availabilityService;
    private CustomerMenuService customerMenuService;

    private static final String REST_ID = "65f000000000000000000001";
    private static final String BRANCH_ID = "65f000000000000000000002";
    private static final String CAT_ID = "65f000000000000000000010";
    private static final String ITEM_VISIBLE = "65f000000000000000000020";
    private static final String ITEM_HIDDEN = "65f000000000000000000021";

    @BeforeEach
    void setUp() {
        availabilityService = new MenuAvailabilityServiceImpl(
                restaurantRepository, defaultMenuItemRepository, branchMenuItemRepository,
                soldOutRepository, categoryRepository);
        customerMenuService = new CustomerMenuService(availabilityService, org.mockito.Mockito.mock(com.dineaura.inventory.InventoryService.class));
    }

    @Test
    void customerViewHidesHiddenItemsAndInactiveCategoriesAndAppliesCustomPrice_BR15_BR16() {
        Restaurant r = new Restaurant();
        r.setId(REST_ID);
        Category activeCat = new Category();
        activeCat.setId(CAT_ID);
        activeCat.setName("Món chính");
        activeCat.setIsActive(true);

        DefaultMenuItem visibleItem = new DefaultMenuItem();
        visibleItem.setId(ITEM_VISIBLE);
        visibleItem.setRestaurantId(REST_ID);
        visibleItem.setCategoryId(CAT_ID);
        visibleItem.setName("Bún chả");
        visibleItem.setBasePrice(50000d);

        DefaultMenuItem hiddenItem = new DefaultMenuItem();
        hiddenItem.setId(ITEM_HIDDEN);
        hiddenItem.setRestaurantId(REST_ID);
        hiddenItem.setCategoryId(CAT_ID);
        hiddenItem.setName("Bún đậu");
        hiddenItem.setBasePrice(45000d);

        DefaultMenuItem unassignedItem = new DefaultMenuItem();
        unassignedItem.setId("65f000000000000000000022");
        unassignedItem.setRestaurantId(REST_ID);
        unassignedItem.setCategoryId(CAT_ID);
        unassignedItem.setName("Pho");
        unassignedItem.setBasePrice(55000d);

        BranchMenuItem customVisible = new BranchMenuItem();
        customVisible.setDefaultMenuItemId(ITEM_VISIBLE);
        customVisible.setCustomPrice(60000d);
        customVisible.setHidden(false);

        BranchMenuItem customHidden = new BranchMenuItem();
        customHidden.setDefaultMenuItemId(ITEM_HIDDEN);
        customHidden.setCustomPrice(45000d);
        customHidden.setHidden(true);

        BranchMenuItemSoldOut sold = new BranchMenuItemSoldOut();
        sold.setDefaultMenuItemId(ITEM_VISIBLE);
        sold.setIsSoldOut(true);

        when(restaurantRepository.findById(REST_ID)).thenReturn(Optional.of(r));
        when(defaultMenuItemRepository.findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(REST_ID, true))
                .thenReturn(List.of(visibleItem, hiddenItem, unassignedItem));
        when(branchMenuItemRepository.findByBranchId(BRANCH_ID)).thenReturn(List.of(customVisible, customHidden));
        when(soldOutRepository.findSoldOutBetween(any(ObjectId.class), any(), any())).thenReturn(List.of(sold));
        when(categoryRepository.findAllById(any())).thenReturn(List.of(activeCat));

        List<MenuItemView> customerMenu = customerMenuService.branchMenu(
                REST_ID, BRANCH_ID, true, CustomerMenuService.Filter.NONE);

        assertThat(customerMenu).hasSize(1);
        assertThat(customerMenu.get(0).id()).isEqualTo(ITEM_VISIBLE);
        assertThat(customerMenu.get(0).price()).isEqualTo(60000d);
        assertThat(customerMenu.get(0).isSoldOut()).isTrue();

        // BR-16: Sold-out item is blocked by checkOrderableItem
        assertThatThrownBy(() -> availabilityService.checkOrderableItem(REST_ID, BRANCH_ID, ITEM_VISIBLE))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("MENU_ITEM_SOLD_OUT");

        // BR-15: When category is deactivated, customer menu excludes its items
        activeCat.setIsActive(false);
        List<MenuItemView> afterCatDisabled = customerMenuService.branchMenu(
                REST_ID, BRANCH_ID, true, CustomerMenuService.Filter.NONE);
        assertThat(afterCatDisabled).isEmpty();
    }
}
