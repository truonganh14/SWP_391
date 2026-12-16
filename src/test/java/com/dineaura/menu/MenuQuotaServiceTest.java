package com.dineaura.menu;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.dto.MenuFilter;
import com.dineaura.menu.repository.MenuQuotaRepository;
import com.dineaura.menu.repository.MenuQuotaRepository.SoldCounts;
import com.dineaura.menu.service.MenuAvailabilityService;
import com.dineaura.menu.service.MenuRealtimePublisher;
import com.dineaura.menu.service.impl.BranchMenuItemServiceImpl;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MenuQuotaServiceTest {
    @Mock RestaurantRepository restaurantRepository;
    @Mock DefaultMenuItemRepository defaultMenuItemRepository;
    @Mock BranchMenuItemRepository branchMenuItemRepository;
    @Mock BranchMenuItemSoldOutRepository soldOutRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock MenuQuotaRepository menuQuotaRepository;
    @Mock MenuRealtimePublisher realtimePublisher;

    private MenuAvailabilityServiceImpl availabilityService;

    private static final String REST_ID = "65f000000000000000000001";
    private static final String BRANCH_ID = "65f000000000000000000002";
    private static final String CAT_ID = "65f000000000000000000010";
    private static final String ITEM_ID = "65f000000000000000000020";

    @BeforeEach
    void setUp() {
        availabilityService = new MenuAvailabilityServiceImpl(
                restaurantRepository, defaultMenuItemRepository, branchMenuItemRepository,
                soldOutRepository, categoryRepository, menuQuotaRepository, realtimePublisher);
    }

    @Test
    void computesMinimumRemainingAcrossDayWeekMonthQuotas() {
        BranchMenuItem b = new BranchMenuItem();
        b.setDailyQuota(10);
        b.setWeeklyQuota(50);
        b.setMonthlyQuota(120);

        assertThat(MenuAvailabilityServiceImpl.computeRemainingServings(b, new SoldCounts(3, 48, 90))).isEqualTo(2);
        assertThat(MenuAvailabilityServiceImpl.computeRemainingServings(b, new SoldCounts(10, 10, 10))).isEqualTo(0);
        assertThat(MenuAvailabilityServiceImpl.computeRemainingServings(b, new SoldCounts(0, 0, 125))).isEqualTo(0);
    }

    @Test
    void autoHidesDishFromCustomerMenuWhenDailyQuotaIsExhaustedButShowsOnAdminMenu() {
        setupBasicMenu(10, 50, 200, new SoldCounts(10, 10, 10));

        List<MenuItemView> customerMenu = availabilityService.branchMenu(REST_ID, BRANCH_ID, true, MenuFilter.NONE);
        assertThat(customerMenu).isEmpty();

        List<MenuItemView> adminMenu = availabilityService.branchMenu(REST_ID, BRANCH_ID, false, MenuFilter.NONE);
        assertThat(adminMenu).hasSize(1);
        assertThat(adminMenu.get(0).remainingServings()).isEqualTo(0);
        assertThat(adminMenu.get(0).quotaExhausted()).isTrue();
        assertThat(adminMenu.get(0).soldToday()).isEqualTo(10);
    }

    @Test
    void emitsRealtimeAutoHideWhenExhaustedAndAutoRestoreWhenStockReturns() {
        Restaurant r = new Restaurant();
        r.setId(REST_ID);
        DefaultMenuItem item = new DefaultMenuItem();
        item.setId(ITEM_ID);
        item.setRestaurantId(REST_ID);
        item.setName("Phở bò");

        BranchMenuItem branchItem = new BranchMenuItem();
        branchItem.setDefaultMenuItemId(ITEM_ID);
        branchItem.setBranchId(BRANCH_ID);
        branchItem.setHidden(false);
        branchItem.setDailyQuota(5);

        when(restaurantRepository.findById(REST_ID)).thenReturn(Optional.of(r));
        when(branchMenuItemRepository.findByBranchId(BRANCH_ID)).thenReturn(List.of(branchItem));
        when(defaultMenuItemRepository.findAllById(List.of(ITEM_ID))).thenReturn(List.of(item));
        when(menuQuotaRepository.soldCountsForBranch(eq(BRANCH_ID), any(), any(), any(), any()))
                .thenReturn(Map.of(ITEM_ID, new SoldCounts(5, 5, 5)))
                .thenReturn(Map.of(ITEM_ID, new SoldCounts(4, 4, 4)));

        availabilityService.notifyQuotaStatus(REST_ID, BRANCH_ID, Set.of(ITEM_ID));
        verify(realtimePublisher).publishMenuStatusChange(REST_ID, BRANCH_ID, item, null, true);

        availabilityService.notifyQuotaStatus(REST_ID, BRANCH_ID, Set.of(ITEM_ID));
        verify(realtimePublisher).publishMenuStatusChange(REST_ID, BRANCH_ID, item, null, false);
    }

    @Test
    void rejectsInvalidQuotaValuesAndOrdering_BR3_12() {
        var tenantService = mock(TenantService.class);
        var mutations = mock(BranchMutationLock.class);
        var lease = mock(BranchMutationLock.Lease.class);
        var service = new BranchMenuItemServiceImpl(
                mock(MenuAvailabilityService.class),
                defaultMenuItemRepository,
                branchMenuItemRepository,
                soldOutRepository,
                tenantService,
                realtimePublisher,
                mutations);

        assertThatThrownBy(() -> service.updateQuota(BRANCH_ID, ITEM_ID, 0, 10, 30))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode").isEqualTo("INVALID_MENU_QUOTA");

        assertThatThrownBy(() -> service.updateQuota(BRANCH_ID, ITEM_ID, 20, 10, 30))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode").isEqualTo("INVALID_MENU_QUOTA");

        assertThatThrownBy(() -> service.updateQuota(BRANCH_ID, ITEM_ID, 10, 50, 40))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode").isEqualTo("INVALID_MENU_QUOTA");

        // Valid quota succeeds
        Branch branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(REST_ID);
        DefaultMenuItem def = new DefaultMenuItem();
        def.setId(ITEM_ID);
        def.setRestaurantId(REST_ID);
        def.setName("Phở bò");
        BranchMenuItem assigned = new BranchMenuItem();
        assigned.setId("65f000000000000000000099");
        assigned.setRestaurantId(REST_ID);
        assigned.setBranchId(BRANCH_ID);
        assigned.setDefaultMenuItemId(ITEM_ID);

        when(mutations.acquire(REST_ID)).thenReturn(lease);
        when(tenantService.requireBranch(BRANCH_ID)).thenReturn(branch);
        when(defaultMenuItemRepository.findByIdAndRestaurantIdAndIsDeletedNot(ITEM_ID, REST_ID, true))
                .thenReturn(Optional.of(def));
        when(branchMenuItemRepository.findByRestaurantIdAndBranchIdAndDefaultMenuItemId(REST_ID, BRANCH_ID, ITEM_ID))
                .thenReturn(Optional.of(assigned));
        when(branchMenuItemRepository.save(any(BranchMenuItem.class))).thenAnswer(inv -> inv.getArgument(0));

        BranchMenuItem saved = service.updateQuota(BRANCH_ID, ITEM_ID, 20, 100, 400);
        assertThat(saved.getDailyQuota()).isEqualTo(20);
        assertThat(saved.getWeeklyQuota()).isEqualTo(100);
        assertThat(saved.getMonthlyQuota()).isEqualTo(400);
    }

    private void setupBasicMenu(Integer daily, Integer weekly, Integer monthly, SoldCounts sold) {
        Restaurant r = new Restaurant();
        r.setId(REST_ID);
        Category cat = new Category();
        cat.setId(CAT_ID);
        cat.setName("Món chính");
        cat.setIsActive(true);

        DefaultMenuItem item = new DefaultMenuItem();
        item.setId(ITEM_ID);
        item.setRestaurantId(REST_ID);
        item.setCategoryId(CAT_ID);
        item.setName("Phở bò");
        item.setBasePrice(75000d);

        BranchMenuItem branchItem = new BranchMenuItem();
        branchItem.setId("65f000000000000000000099");
        branchItem.setDefaultMenuItemId(ITEM_ID);
        branchItem.setBranchId(BRANCH_ID);
        branchItem.setHidden(false);
        branchItem.setDailyQuota(daily);
        branchItem.setWeeklyQuota(weekly);
        branchItem.setMonthlyQuota(monthly);

        when(restaurantRepository.findById(REST_ID)).thenReturn(Optional.of(r));
        when(defaultMenuItemRepository.findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(REST_ID, true))
                .thenReturn(List.of(item));
        when(branchMenuItemRepository.findByBranchId(BRANCH_ID)).thenReturn(List.of(branchItem));
        when(soldOutRepository.findSoldOutBetween(any(ObjectId.class), any(), any())).thenReturn(List.of());
        when(categoryRepository.findAllById(any())).thenReturn(List.of(cat));
        when(menuQuotaRepository.soldCountsForBranch(eq(BRANCH_ID), any(), any(), any(), any()))
                .thenReturn(Map.of(ITEM_ID, sold));
    }
}
