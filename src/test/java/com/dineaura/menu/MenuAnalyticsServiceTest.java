package com.dineaura.menu;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.menu.repository.MenuAnalyticsRepository;
import com.dineaura.menu.service.impl.MenuAnalyticsServiceImpl;
import com.dineaura.order.OrderItem;
import com.dineaura.order.OrderItemRepository;
import com.dineaura.order.OrderItemStatus;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MenuAnalyticsServiceTest {
    @Mock TenantService tenantService;
    @Mock RestaurantRepository restaurantRepository;
    @Mock MenuAnalyticsRepository menuAnalyticsRepository;
    @Mock OrderItemRepository orderItemRepository;

    @InjectMocks MenuAnalyticsServiceImpl service;

    private static final String REST_ID = "65f000000000000000000001";
    private static final String BRANCH_ID = "65f000000000000000000002";

    @Test
    void topItemsExcludesCancelledAndRanksDescendingByQuantity_BR27() {
        Branch branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(REST_ID);
        Restaurant r = new Restaurant();
        r.setId(REST_ID);

        OrderItem pho = new OrderItem();
        pho.setOrderId("ord1");
        pho.setMenuItemId("m1");
        pho.setNameSnapshot("Phở bò");
        pho.setPriceSnapshot(50000d);
        pho.setTaxRateSnapshot(10d);
        pho.setQuantity(2);
        pho.setStatus(OrderItemStatus.SERVED);

        OrderItem bunCha = new OrderItem();
        bunCha.setOrderId("ord1");
        bunCha.setMenuItemId("m3");
        bunCha.setNameSnapshot("Bún chả");
        bunCha.setPriceSnapshot(45000d);
        bunCha.setTaxRateSnapshot(0d);
        bunCha.setQuantity(5);
        bunCha.setStatus(OrderItemStatus.SERVED);

        OrderItem cancelled = new OrderItem();
        cancelled.setOrderId("ord1");
        cancelled.setMenuItemId("m2");
        cancelled.setNameSnapshot("Trà đá");
        cancelled.setPriceSnapshot(10000d);
        cancelled.setTaxRateSnapshot(0d);
        cancelled.setQuantity(99);
        cancelled.setStatus(OrderItemStatus.CANCELLED);

        when(tenantService.requireBranch(BRANCH_ID)).thenReturn(branch);
        when(restaurantRepository.findById(REST_ID)).thenReturn(Optional.of(r));
        when(menuAnalyticsRepository.findPaidOrderIdsInRange(eq(REST_ID), eq(BRANCH_ID), any(), any()))
                .thenReturn(List.of("ord1"));
        when(orderItemRepository.findByOrderIdIn(List.of("ord1"))).thenReturn(List.of(pho, bunCha, cancelled));

        var report = service.topSellingByBranch(BRANCH_ID, null, null, "7d", 10);
        assertThat(report.scope()).isEqualTo("branch");
        assertThat(report.items()).hasSize(2);
        assertThat(report.items().get(0).name()).isEqualTo("Bún chả");
        assertThat(report.items().get(0).quantity()).isEqualTo(5L);
        assertThat(report.items().get(1).name()).isEqualTo("Phở bò");
        assertThat(report.items().get(1).totalRevenue()).isEqualTo(110000L);
    }

    @Test
    void rejectsReversedDateRange() {
        Branch branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(REST_ID);
        when(tenantService.requireBranch(BRANCH_ID)).thenReturn(branch);
        when(restaurantRepository.findById(REST_ID)).thenReturn(Optional.of(new Restaurant()));

        assertThatThrownBy(() -> service.topSellingByBranch(BRANCH_ID, "2026-12-10", "2026-12-01", null, 10))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("INVALID_FIELDS");
    }

    @Test
    void rejectsInvalidDateFormat() {
        Branch branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(REST_ID);
        when(tenantService.requireBranch(BRANCH_ID)).thenReturn(branch);
        when(restaurantRepository.findById(REST_ID)).thenReturn(Optional.of(new Restaurant()));

        assertThatThrownBy(() -> service.topSellingByBranch(BRANCH_ID, "10-12-2026", null, null, 10))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("INVALID_FIELDS");
    }
}
