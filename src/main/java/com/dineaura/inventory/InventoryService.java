package com.dineaura.inventory;

import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import static com.dineaura.inventory.StockRules.*;

import com.dineaura.branch.Branch;
import com.dineaura.order.Order;
import com.dineaura.order.OrderItem;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.order.OrderItemStatus;
import com.dineaura.menu.service.BranchMenuItemService;
import com.dineaura.tasknotif.TaskNotifService;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
@RequiredArgsConstructor
public class InventoryService {
    private final MongoTemplate db;
    private final StockLedger ledger;
    private final TenantService tenant;
    private final BranchMenuItemService menu;
    private final TaskNotifService notifications;
    /** Khong co trong test don vi: khi do announce khong lam gi. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.dineaura.menu.service.MenuRealtimePublisher realtime;

    public Map<String, BigDecimal> plan(String restaurant, String menuId) {
        Recipe recipe = db.findOne(query(where("restaurantId").is(restaurant)
                .and("menuItemId").is(menuId)), Recipe.class);
        Map<String, BigDecimal> plan = new LinkedHashMap<>();
        if (recipe == null) return plan;
        for (Line line : recipe.lines) plan.put(line.ingredientId, line.quantity);
        return plan;
    }

    @Transactional
    public void consumeFor(Branch branch, OrderItem item) {
        StockWriteGuard.lock(branch.getRestaurantId());
        Map<String, BigDecimal> plan = item.getStockPlan();
        if (plan == null) plan = plan(branch.getRestaurantId(), item.getMenuItemId());
        if (db.exists(query(where("type").is("CONSUME").and("refId").is(item.getId())
                .and("branchId").is(branch.getId())), Movement.class)) return;
        for (var entry : plan.entrySet()) {
            Line line = new Line();
            line.ingredientId = entry.getKey();
            BigDecimal used = entry.getValue().multiply(BigDecimal.valueOf(item.getQuantity()));
            ledger.post(branch, "CONSUME", item.getId(), line, used.negate(), item.getNameSnapshot());
        }
    }

    int servings(Branch branch, Recipe recipe) {
        int portions = Integer.MAX_VALUE;
        for (Line line : recipe.lines) {
            Balance stock = ledger.balance(branch, line.ingredientId);
            BigDecimal count = stock.quantity.divideToIntegralValue(line.quantity);
            if (count.signum() <= 0) return 0;
            if (count.compareTo(BigDecimal.valueOf(portions)) < 0) portions = count.intValue();
        }
        return portions;
    }

    @TransactionalEventListener
    public void recipeChanged(RecipeChanged change) {
        Recipe recipe = change.recipe();
        var scope = where("restaurantId").is(recipe.restaurantId).and("isActive").is(true).and("isDeleted").ne(true);
        for (Branch branch : db.find(query(scope), Branch.class)) {
            boolean empty = !recipe.lines.isEmpty() && servings(branch, recipe) == 0;
            menu.updateInventoryStatus(branch.getId(), recipe.menuItemId, empty);
        }
    }

    @TransactionalEventListener
    public void changed(StockChange change) {
        Balance stock = change.balance();
        if (change.alert()) {
            notifications.lowStock(change.name(), stock.restaurantId, stock.branchId);
        }
        var user = com.dineaura.security.CurrentUser.require();
        var context = tenant.resolveContextForUser(user);
        if (!user.is(com.dineaura.user.Role.OWNER) && !context.branchIds().contains(stock.branchId)) return;
        Branch branch = ledger.branch(stock.branchId);
        var affected = where("restaurantId").is(stock.restaurantId).and("lines.ingredientId").is(stock.ingredientId);
        for (Recipe recipe : db.find(query(affected), Recipe.class)) {
            // A deleted dish keeps its recipe; asking the menu about it fails and would skip the dishes after it.
            if (!db.exists(query(where("id").is(recipe.menuItemId).and("isDeleted").ne(true)), DefaultMenuItem.class)) continue;
            menu.updateInventoryStatus(stock.branchId, recipe.menuItemId, servings(branch, recipe) == 0);
        }
    }

    // ------------------------------------------------------------ dat va duyet mon theo ton (BR5-38 -> BR5-40)

    /** So phan con dat duoc cua tung mon co dinh luong: ton tru phan cua cac mon dang cho duyet (BR5-38). */
    public Map<String, Integer> portionsLeft(String restaurant, String branch) {
        Map<String, BigDecimal> left = available(restaurant, branch, true);
        Map<String, Integer> result = new HashMap<>();
        for (Recipe recipe : recipes(restaurant).values()) {
            if (recipe.lines != null && !recipe.lines.isEmpty()) result.put(recipe.menuItemId, portions(recipe, left));
        }
        return result;
    }

    /**
     * BR5-38: so phan con dat duoc vua doi vi dat, sua, huy mon -> phat {@code menuItem:soldOut} mot lan cho chi
     * nhanh de may khach tai lai thuc don. Bo qua neu khong mon nao co dinh luong (tranh bao thua cho nhan vien).
     */
    public void notifyPortionsChanged(String restaurant, String branch, Collection<String> menuIds) {
        if (realtime == null || menuIds == null || menuIds.isEmpty()) return;
        Map<String, Recipe> recipes = recipes(restaurant);
        menuIds.stream()
                .filter(id -> recipes.containsKey(id) && recipes.get(id).lines != null && !recipes.get(id).lines.isEmpty())
                .findFirst()
                .map(id -> db.findById(id, DefaultMenuItem.class))
                .ifPresent(dish -> realtime.publishMenuStatusChange(restaurant, branch, dish, null, null));
    }

    /**
     * Tu choi neu ton khong du cho cac mon them vao. {@code afterPending}: tru truoc phan cua mon dang cho duyet
     * (khach dat, BR5-38); false khi nhan vien duyet, vi phan duoc duyet da nam trong phan cho duyet (BR5-39).
     */
    public void requireStock(String restaurant, String branch, Map<String, Integer> added, boolean afterPending,
                             Map<String, String> names) {
        Map<String, Recipe> recipes = recipes(restaurant);
        Map<String, BigDecimal> left = available(restaurant, branch, afterPending);
        Map<String, BigDecimal> needed = new HashMap<>();
        added.forEach((menu, quantity) -> use(needed, recipes.get(menu), quantity));
        for (var need : needed.entrySet()) {
            if (need.getValue().compareTo(left.getOrDefault(need.getKey(), BigDecimal.ZERO)) <= 0) continue;
            for (String menu : added.keySet()) {
                Recipe recipe = recipes.get(menu);
                if (recipe == null || recipe.lines.stream().noneMatch(l -> l.ingredientId.equals(need.getKey()))) continue;
                throw ApiException.badRequest("MENU_ITEM_INSUFFICIENT_STOCK", "Món " + names.getOrDefault(menu, menu)
                        + " chỉ còn " + portions(recipe, left) + " phần.");
            }
        }
    }

    /**
     * Ghi so cho mot mon trong don theo trang thai va so luong hien tai: da duyet thi tru du dinh luong x so luong,
     * cho duyet hoac da huy thi tra lai het (BR5-9, BR5-40, INV5-2). Goi lai nhieu lan khong ghi them.
     */
    @Transactional
    public void syncStock(Branch branch, OrderItem item) {
        Map<String, BigDecimal> plan = item.getStockPlan();
        if (plan == null) plan = plan(branch.getRestaurantId(), item.getMenuItemId());
        String status = item.getStatus();
        boolean keep = !OrderItemStatus.PENDING.equals(status) && !OrderItemStatus.CANCELLED.equals(status);
        BigDecimal portions = BigDecimal.valueOf(keep ? item.getQuantity() : 0);
        List<Movement> done = db.find(query(where("branchId").is(branch.getId()).and("refId").is(item.getId())
                .and("type").in("CONSUME", "RETURN")), Movement.class);
        Map<String, BigDecimal> used = new LinkedHashMap<>();
        for (Movement row : done) used.merge(row.ingredientId, row.quantity.negate(), BigDecimal::add);
        Set<String> ingredients = new LinkedHashSet<>(plan.keySet());
        ingredients.addAll(used.keySet());
        int count = done.size();
        for (String ingredient : ingredients) {
            BigDecimal want = plan.getOrDefault(ingredient, BigDecimal.ZERO).multiply(portions);
            BigDecimal delta = want.subtract(used.getOrDefault(ingredient, BigDecimal.ZERO));
            if (delta.signum() == 0) continue;
            Line line = new Line();
            line.ingredientId = ingredient;
            String type = delta.signum() > 0 ? "CONSUME" : "RETURN";
            String suffix = done.isEmpty() && "CONSUME".equals(type) ? "" : "@" + (++count);
            ledger.post(branch, type, item.getId(), line, delta.negate(), item.getNameSnapshot(), suffix);
        }
    }

    private Map<String, Recipe> recipes(String restaurant) {
        Map<String, Recipe> result = new HashMap<>();
        for (Recipe recipe : db.find(query(where("restaurantId").is(restaurant)), Recipe.class)) {
            if (recipe.lines != null) result.put(recipe.menuItemId, recipe);
        }
        return result;
    }

    /** Ton tung nguyen lieu cua chi nhanh, co the tru phan cua cac mon dang cho duyet trong don chua tra tien. */
    private Map<String, BigDecimal> available(String restaurant, String branch, boolean afterPending) {
        Map<String, BigDecimal> left = new HashMap<>();
        for (Balance stock : db.find(query(where("branchId").is(branch)), Balance.class)) {
            left.put(stock.ingredientId, stock.quantity);
        }
        if (!afterPending) return left;
        List<String> open = db.find(query(where("branchId").is(branch).and("isPaid").ne(true)), Order.class)
                .stream().map(Order::getId).toList();
        if (open.isEmpty()) return left;
        Map<String, Recipe> recipes = recipes(restaurant);
        Map<String, BigDecimal> waiting = new HashMap<>();
        for (OrderItem item : db.find(query(where("orderId").in(open).and("status").is(OrderItemStatus.PENDING)),
                OrderItem.class)) {
            use(waiting, recipes.get(item.getMenuItemId()), item.getQuantity());
        }
        waiting.forEach((ingredient, quantity) -> left.merge(ingredient, quantity.negate(), BigDecimal::add));
        return left;
    }

    private static void use(Map<String, BigDecimal> totals, Recipe recipe, Integer quantity) {
        if (recipe == null || quantity == null) return;
        for (Line line : recipe.lines) {
            totals.merge(line.ingredientId, line.quantity.multiply(BigDecimal.valueOf(quantity)), BigDecimal::add);
        }
    }

    private static int portions(Recipe recipe, Map<String, BigDecimal> left) {
        int portions = Integer.MAX_VALUE;
        for (Line line : recipe.lines) {
            BigDecimal stock = left.getOrDefault(line.ingredientId, BigDecimal.ZERO);
            if (stock.signum() <= 0) return 0;
            portions = Math.min(portions, stock.divideToIntegralValue(line.quantity).intValue());
        }
        return portions == Integer.MAX_VALUE ? 0 : portions;
    }
}
