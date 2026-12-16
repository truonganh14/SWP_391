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

class CookingServiceTest {
    @Test
    void kitchenStatusSurvivesStockFailureAndRetryUsesOriginalRecipe() {
        var inventory = mock(InventoryService.class);
        var orders = mock(OrderItemRepository.class);
        var db = mock(MongoTemplate.class);
        var users = mock(UserRepository.class);
        var access = mock(BranchAccess.class);
        var service = new CookingService(inventory, access, orders, db, users);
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
        doThrow(new IllegalStateException()).doNothing().when(inventory).consumeFor(branch, item);
        service.start(actor, order, item);
        verify(orders).save(item);
        assertThat(item.getStockPendingBranch()).isEqualTo("branch");
        assertThat(item.getStockPlan()).containsEntry("flour", BigDecimal.TEN);
        when(users.findById("cook")).thenReturn(Optional.of(account));
        when(db.find(any(Query.class), eq(OrderItem.class))).thenReturn(List.of(item));
        var before = SecurityContextHolder.getContext();
        service.retryPending();
        assertThat(SecurityContextHolder.getContext()).isSameAs(before);
        verify(inventory, times(2)).consumeFor(branch, item);
        verify(inventory).plan("restaurant", "dish");
        verify(db).updateFirst(any(Query.class), any(Update.class), eq(OrderItem.class));
    }
}
