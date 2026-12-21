package com.dineaura.order;

import com.dineaura.inventory.InventoryService;
import com.dineaura.inventory.StockLock;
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

/**
 * Cau noi don hang va kho (WF4 <-> WF5): kiem tra ton truoc khi duyet, ghi so kho khi duyet, doi so luong
 * hoac huy mon da duyet (BR4-25, BR5-9, BR5-40). Ghi so loi thi giu trang thai mon va thu lai moi 30 giay.
 */
@Service
@lombok.extern.slf4j.Slf4j
@RequiredArgsConstructor
public class OrderStockService {
    private final InventoryService inventory;
    private final BranchAccess access;
    private final OrderItemRepository items;

    private final MongoTemplate db;
    private final UserRepository users;

    /** Tu choi neu kho khong du cho cac mon them vao (BR5-38, BR5-39). */
    void requireStock(Order order, List<OrderItem> added, boolean afterPending) {
        java.util.Map<String, Integer> portions = new java.util.HashMap<>();
        java.util.Map<String, String> names = new java.util.HashMap<>();
        for (OrderItem item : added) {
            portions.merge(item.getMenuItemId(), item.getQuantity(), Integer::sum);
            names.put(item.getMenuItemId(), item.getNameSnapshot());
        }
        inventory.requireStock(order.getRestaurantId(), order.getBranchId(), portions, afterPending, names);
    }

    /** BR5-38: bao cac ban tai lai thuc don khi so phan con dat duoc cua mon vua doi. */
    void notifyPortionsChanged(Order order, OrderItem item) {
        inventory.notifyPortionsChanged(order.getRestaurantId(), order.getBranchId(), List.of(item.getMenuItemId()));
    }

    /** Nhan vien vua duyet, doi so luong, huy hoac bat dau nau mon: ghi so kho cho dung voi mon luc nay. */
    void syncStock(AuthUser user, Order order, OrderItem item) {
        handOff(user.id(), order, item);
        deliver(user, item);
    }

    /** Khach giam hoac huy mon da duyet: ghi so thay mat nhan vien da duyet don (BR5-40). */
    public void syncStockForGuest(Order order, OrderItem item) {
        if (order.getStaffId() == null) return;
        handOff(order.getStaffId(), order, item);
        retry(item);
    }

    // Chup dinh luong mon lan dau va danh dau mon cho ghi so kho
    private void handOff(String by, Order order, OrderItem item) {
        // Chup dinh luong lan dau de lan cong tra sau dung dung dinh luong da tru (BR5-15).
        if (item.getStockPlan() == null) {
            try {
                var plan = inventory.plan(order.getRestaurantId(), item.getMenuItemId());
                item.setStockPlan(plan.isEmpty() ? null : plan);
            } catch (RuntimeException unavailable) {
                log.warn("Recipe unavailable for order item {}", item.getId());
            }
        }
        // Save the handoff together with the item status, before attempting the ledger.
        item.setStockPendingBranch(order.getBranchId());
        item.setStockPendingBy(by);
        items.save(item);
    }

    // Ghi so kho trong khoa chi nhanh; loi thi giu danh dau de thu lai
    private void deliver(AuthUser user, OrderItem item) {
        String branchId = item.getStockPendingBranch();
        try {
            var branch = access.check(user, branchId);
            StockLock.within(branchId, () -> {
                inventory.syncStock(branch, item);
                return null;
            });
            var pending = where("id").is(item.getId()).and("stockPendingBranch").is(branchId);
            var clear = new Update().unset("stockPendingBranch").unset("stockPendingBy");
            db.updateFirst(query(pending), clear, OrderItem.class);
        } catch (RuntimeException error) {
            log.warn("Stock handoff pending for order item {} ({})", item.getId(), error.getClass().getSimpleName());
        }
    }

    // Moi 30 giay thu lai cac mon ghi so kho bi loi
    @Scheduled(fixedDelay = 30000)
    void retryPending() {
        var pending = where("stockPendingBranch").ne(null);
        for (OrderItem item : db.find(query(pending).limit(50), OrderItem.class)) {
            retry(item);
        }
    }

    // Thu ghi so kho lai cho 1 mon thay mat nhan vien da duyet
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
