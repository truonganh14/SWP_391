package com.dineaura.order;

import com.dineaura.inventory.InventoryService;
import com.dineaura.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import com.dineaura.user.UserRepository;
import com.dineaura.user.Role;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@lombok.extern.slf4j.Slf4j
@RequiredArgsConstructor
class CookingService {
    private final InventoryService inventory;
    private final BranchAccess access;
    private final OrderItemRepository items;

    private final MongoTemplate db;
    private final UserRepository users;

    void start(AuthUser user, Order order, OrderItem item) {
        try {
            item.setStockPlan(inventory.plan(order.getRestaurantId(), item.getMenuItemId()));
        } catch (RuntimeException unavailable) {
            log.warn("Recipe unavailable for order item {}", item.getId());
        }
        if (item.getStockPlan() != null && item.getStockPlan().isEmpty()) {
            item.setStockPlan(null);
            items.save(item);
            return;
        }
        // Save the handoff together with the kitchen status, before attempting the ledger.
        item.setStockPendingBranch(order.getBranchId());
        item.setStockPendingBy(user.id());
        items.save(item);
        deliver(user, item);
    }

    private void deliver(AuthUser user, OrderItem item) {
        String branchId = item.getStockPendingBranch();
        try {
            inventory.consumeFor(access.check(user, branchId), item);
            var pending = where("id").is(item.getId()).and("stockPendingBranch").is(branchId);
            var clear = new Update().unset("stockPendingBranch").unset("stockPendingBy").unset("stockPlan");
            db.updateFirst(query(pending), clear, OrderItem.class);
        } catch (RuntimeException error) {
            log.warn("Stock handoff pending for order item {} ({})", item.getId(), error.getClass().getSimpleName());
        }
    }

    @Scheduled(fixedDelay = 30000)
    void retryPending() {
        var pending = where("stockPendingBranch").ne(null);
        for (OrderItem item : db.find(query(pending).limit(50), OrderItem.class)) {
            retry(item);
        }
    }

    private void retry(OrderItem item) {
        var account = users.findById(item.getStockPendingBy()).orElse(null);
        if (account == null || !account.accountActive() || account.temporarilyLocked()) return;
        AuthUser actor = AuthUser.of(account);
        if (!actor.is(Role.OWNER, Role.MANAGER, Role.KDS, Role.STAFF)) return;
        var previous = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(actor, null, List.of()));
        try {
            SecurityContextHolder.setContext(context);
            deliver(actor, item);
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }
}
