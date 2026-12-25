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
import com.dineaura.menu.*;
import com.dineaura.menu.service.MenuAvailabilityService;
import com.dineaura.order.OrderItem;
import com.dineaura.order.OrderItemStatus;
import java.time.LocalDate;
import java.time.ZoneId;
import java.math.RoundingMode;
import org.springframework.data.domain.Sort;

@Service
@RequiredArgsConstructor
class StockReports {
    private final MongoTemplate db;
    private final CatalogService catalog;
    private final StockLedger ledger;
    private final TenantService tenant;
    private final InventoryService inventory;
    private final DefaultMenuItemRepository dishes;
    private final BranchMenuItemRepository overrides;
    private final MenuAvailabilityService prices;

    record Location(String id, String name, boolean accessible) {}

    // Lấy danh sách chi nhánh của nhà hàng kèm cờ quyền truy cập
    List<Location> locations() {
        Set<String> allowed = tenant.getAccessibleBranchIds();
        var criteria = where("restaurantId").is(tenant.getCurrentRestaurantId())
                .and("isActive").is(true).and("isDeleted").ne(true);
        List<Location> result = new ArrayList<>();
        for (Branch branch : db.find(query(criteria), Branch.class)) {
            result.add(new Location(branch.getId(), branch.getName(), allowed.contains(branch.getId())));
        }
        return result;
    }

    // Lấy bảng tồn kho nguyên liệu và số phần món còn nấu được tại chi nhánh
    Map<String, Object> stocks(String id, boolean lowOnly) {
        Branch branch = ledger.branch(id);
        List<Map<String, Object>> rows = new ArrayList<>();
        boolean financial = com.dineaura.security.CurrentUser.hasRole(
                com.dineaura.user.Role.OWNER, com.dineaura.user.Role.MANAGER);
        for (Ingredient item : catalog.ingredients()) {
            Balance stock = ledger.balance(branch, item.id);
            boolean low = stock.quantity.compareTo(item.minStock) < 0;
            if (lowOnly && !low) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("ingredientId", item.id);
            row.put("quantity", stock.quantity);
            row.put("low", low);
            if (financial) row.put("avgCost", stock.avgCost);
            rows.add(row);
        }
        Map<String, Integer> portions = new HashMap<>();
        for (Recipe recipe : db.find(query(where("restaurantId").is(branch.getRestaurantId())), Recipe.class)) {
            if (!recipe.lines.isEmpty()) portions.put(recipe.menuItemId, inventory.servings(branch, recipe));
        }
        return Map.of("rows", rows, "portions", portions);
    }

    record MenuCost(String id, String name, double price, Long cost, Double margin) {}

    // Tính giá vốn và lãi gộp cho tất cả món đang bán tại chi nhánh
    List<MenuCost> costs(String id) {
        Branch branch = ledger.branch(id);
        String own = branch.getRestaurantId();
        List<MenuCost> result = new ArrayList<>();
        for (DefaultMenuItem dish : dishes.findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(own, true)) {
            var override = overrides.findByRestaurantIdAndBranchIdAndDefaultMenuItemId(own, id, dish.getId());
            double price = prices.resolveEffectivePrice(dish, override.orElse(null));
            Recipe recipe = catalog.recipe(dish.getId());
            BigDecimal total = BigDecimal.ZERO;
            for (Line line : recipe.lines) {
                long cost = ledger.balance(branch, line.ingredientId).avgCost;
                total = total.add(line.quantity.multiply(BigDecimal.valueOf(cost)));
            }
            Long cost = recipe.lines.isEmpty() ? null : total.setScale(0, RoundingMode.HALF_UP).longValueExact();
            result.add(new MenuCost(dish.getId(), dish.getName(), price, cost, cost == null ? null : price - cost));
        }
        return result;
    }

    // Chuyển ngày sang thời điểm bắt đầu ngày theo giờ Việt Nam
    private Instant start(LocalDate date) {
        return date.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
    }

    // Lấy danh sách biến động kho đã chuẩn hóa đơn vị theo chi nhánh và khoảng ngày
    List<Movement> movements(String branch, String ingredient, LocalDate from, LocalDate to) {
        check(!from.isAfter(to), "INVALID_FIELDS");
        String own = ledger.branch(branch).getRestaurantId();
        var filter = where("restaurantId").is(own).and("branchId").is(branch)
                .and("createdAt").gte(start(from)).lt(start(to.plusDays(1)));
        if (ingredient != null) filter.and("ingredientId").is(ingredient);
        List<Movement> rows = db.find(query(filter).with(Sort.by("createdAt")), Movement.class);
        StockUnits.normalizeHistory(db, own, rows);
        return rows;
    }

    // Tổng hợp báo cáo nhập xuất tồn hao hụt theo khoảng ngày cho chi nhánh hoặc toàn chuỗi
    Map<String, Map<String, BigDecimal>> report(String id, LocalDate from, LocalDate to) {
        Map<String, Map<String, BigDecimal>> result = new LinkedHashMap<>();
        Instant boundary = start(from);
        check(!from.isAfter(to), "INVALID_FIELDS");
        Set<String> branches = id == null ? tenant.getAccessibleBranchIds() : Set.of(id);
        for (String branch : branches) {
            for (Movement row : movements(branch, null, LocalDate.of(1970, 1, 1), to)) {
                Map<String, BigDecimal> amounts = result.get(row.ingredientId);
                if (amounts == null) {
                    amounts = new LinkedHashMap<>();
                    result.put(row.ingredientId, amounts);
                }
                String type = row.createdAt.isBefore(boundary) ? "begin" : row.type;
                // RETURN la phan cong tra cua mon da duyet (BR5-29): gop vao xuat; mon huy thi ca hai vao hao hut.
                if ("RETURN".equals(type)) type = "CONSUME";
                if ("CONSUME".equals(type) && cancelled(row.refId)) type = "WASTE";
                amounts.merge(type, row.quantity, BigDecimal::add);
                amounts.merge("end", row.quantity, BigDecimal::add);
            }
        }
        return result;
    }

    // Kiểm tra món ăn trong đơn đã bị hủy sau khi trừ kho hay chưa
    private boolean cancelled(String id) {
        return db.exists(query(where("id").is(id).and("status").is(OrderItemStatus.CANCELLED)), OrderItem.class);
    }
}
