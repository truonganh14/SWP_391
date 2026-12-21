package com.dineaura.order;

import com.dineaura.branch.Branch;
import com.dineaura.inventory.InventoryService;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;

class OrderStockServiceTest {
    @Test
    void kitchenStatusSurvivesStockFailureAndRetryUsesOriginalRecipe() {
        var inventory = mock(InventoryService.class);
        var orders = mock(OrderItemRepository.class);
        var db = mock(MongoTemplate.class);
        var users = mock(UserRepository.class);
        var access = mock(BranchAccess.class);
        var service = new OrderStockService(inventory, access, orders, db, users);
        User account = new User();
        account.setId("cook");
        account.setRole(Role.KDS);
        account.setBranchId("branch");
        AuthUser actor = AuthUser.of(account);
        Branch branch = new Branch();
        branch.setId("branch");
        Order order = new Order();
        order.setBranchId("branch");
        order.setRestaurantId("restaurant");
        OrderItem item = new OrderItem();
        item.setId("item");
        item.setMenuItemId("dish");
        item.setStatus(OrderItemStatus.COOKING);
        when(access.check(actor, "branch")).thenReturn(branch);
        when(inventory.plan("restaurant", "dish")).thenReturn(Map.of("flour", BigDecimal.TEN));
        doThrow(new IllegalStateException()).doNothing().when(inventory).syncStock(branch, item);
        service.syncStock(actor, order, item);
        verify(orders).save(item);
        assertThat(item.getStockPendingBranch()).isEqualTo("branch");
        assertThat(item.getStockPlan()).containsEntry("flour", BigDecimal.TEN);
        when(users.findById("cook")).thenReturn(Optional.of(account));
        when(db.find(any(Query.class), eq(OrderItem.class))).thenReturn(List.of(item));
        var before = SecurityContextHolder.getContext();
        service.retryPending();
        assertThat(SecurityContextHolder.getContext()).isSameAs(before);
        verify(inventory, times(2)).syncStock(branch, item);
        verify(inventory).plan("restaurant", "dish");
        verify(db).updateFirst(any(Query.class), any(Update.class), eq(OrderItem.class));
    }

    /** BR5-40: khach huy mon da duyet thi ghi so thay mat nhan vien da duyet don; chua ai duyet thi bo qua. */
    @Test
    void guestCancellationIsRecordedAsTheStaffWhoConfirmed() {
        var inventory = mock(InventoryService.class);
        var orders = mock(OrderItemRepository.class);
        var users = mock(UserRepository.class);
        var access = mock(BranchAccess.class);
        var service = new OrderStockService(inventory, access, orders, mock(MongoTemplate.class), users);
        User account = new User();
        account.setId("staff");
        account.setRole(Role.STAFF);
        account.setBranchId("branch");
        Branch branch = new Branch();
        branch.setId("branch");
        Order order = new Order();
        order.setBranchId("branch");
        order.setRestaurantId("restaurant");
        OrderItem item = new OrderItem();
        item.setId("item");
        item.setMenuItemId("dish");
        item.setStatus(OrderItemStatus.CANCELLED);
        when(inventory.plan("restaurant", "dish")).thenReturn(Map.of());

        service.syncStockForGuest(order, item);
        verifyNoInteractions(users);

        order.setStaffId("staff");
        when(users.findById("staff")).thenReturn(Optional.of(account));
        when(access.check(any(AuthUser.class), eq("branch"))).thenReturn(branch);
        var before = SecurityContextHolder.getContext();
        service.syncStockForGuest(order, item);
        assertThat(SecurityContextHolder.getContext()).isSameAs(before);
        assertThat(item.getStockPendingBy()).isEqualTo("staff");
        verify(inventory).syncStock(branch, item);
    }
}
