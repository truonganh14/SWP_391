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
import com.dineaura.order.OrderItem;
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

    // Lấy bản đồ định lượng nguyên liệu theo mã món ăn của nhà hàng
    public Map<String, BigDecimal> plan(String restaurant, String menuId) {
        Recipe recipe = db.findOne(query(where("restaurantId").is(restaurant)
                .and("menuItemId").is(menuId)), Recipe.class);
        Map<String, BigDecimal> plan = new LinkedHashMap<>();
        if (recipe == null) return plan;
        for (Line line : recipe.lines) plan.put(line.ingredientId, line.quantity);
        return plan;
    }

    // Trừ kho nguyên liệu khi bếp bắt đầu nấu một món trong đơn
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

    // Tính số phần món ăn tối đa còn nấu được dựa trên tồn kho chi nhánh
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

    // Cập nhật trạng thái hết món theo kho tại các chi nhánh khi định lượng thay đổi
    @TransactionalEventListener
    public void recipeChanged(RecipeChanged change) {
        Recipe recipe = change.recipe();
        var scope = where("restaurantId").is(recipe.restaurantId).and("isActive").is(true).and("isDeleted").ne(true);
        for (Branch branch : db.find(query(scope), Branch.class)) {
            boolean empty = !recipe.lines.isEmpty() && servings(branch, recipe) == 0;
            menu.updateInventoryStatus(branch.getId(), recipe.menuItemId, empty);
        }
    }

    // Gửi cảnh báo tồn thấp và cập nhật trạng thái hết món khi tồn kho thay đổi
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
            menu.updateInventoryStatus(stock.branchId, recipe.menuItemId, servings(branch, recipe) == 0);
        }
    }
}
