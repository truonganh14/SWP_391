package com.dineaura.inventory;

import com.dineaura.common.ApiException;
import com.dineaura.order.OrderItem;
import org.springframework.data.mongodb.core.MongoTemplate;
import java.math.BigDecimal;
import java.util.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import static com.dineaura.inventory.TicketService.*;

final class StockUnits {
    private static final List<Map<String, Integer>> GROUPS = List.of(
            Map.of("mg", -3, "g", 0, "kg", 3, "tấn", 6),
            Map.of("ml", 0, "cl", 1, "dl", 2, "l", 3),
            Map.of("mm", 0, "cm", 1, "m", 3));

    // Tạo ngoại lệ dữ liệu không hợp lệ với thông báo chi tiết
    private static ApiException invalid(String message) {
        return ApiException.badRequest("INVALID_FIELDS", message);
    }

    // Tính lũy thừa cơ số 10 khi quy đổi giữa hai đơn vị đo cùng nhóm
    private static int power(String from, String to) {
        if (from.equals(to)) return 0;
        String a = from.strip().toLowerCase(Locale.ROOT);
        String b = to.strip().toLowerCase(Locale.ROOT);
        for (Map<String, Integer> group : GROUPS) {
            if (group.containsKey(a) && group.containsKey(b)) return group.get(a) - group.get(b);
        }
        throw invalid("Chỉ đổi được các đơn vị đo cùng nhóm.");
    }

    // Quy đổi số lượng theo bậc mũ và kiểm tra tối đa 3 chữ số thập phân
    private static BigDecimal amount(BigDecimal n, int shift) {
        BigDecimal result = n.scaleByPowerOfTen(shift).stripTrailingZeros();
        if (result.scale() > 3 || result.abs().compareTo(BigDecimal.valueOf(9007199254740991L)) > 0) {
            throw invalid("Không thể đổi chính xác số lượng hoặc hệ số với tối đa 3 chữ số thập phân.");
        }
        return result.scale() < 0 ? result.setScale(0) : result;
    }

    // Quy đổi đơn giá nguyên đồng theo bậc mũ khi đổi đơn vị
    private static long price(long n, int shift) {
        try {
            return BigDecimal.valueOf(n).scaleByPowerOfTen(-shift).longValueExact();
        } catch (ArithmeticException error) {
            throw invalid("Đơn giá sau quy đổi phải là số nguyên đồng và không vượt giới hạn.");
        }
    }

    // Kiểm tra nguyên liệu có đang nằm trong chứng từ hoặc công thức nào không
    private static boolean linked(MongoTemplate db, Ingredient item, String collection, String... states) {
        var c = where("restaurantId").is(item.restaurantId).and("lines.ingredientId").is(item.id);
        if (states.length > 0) c.and("status").in((Object[]) states);
        return db.exists(query(c), collection);
    }

    // Chặn sửa trực tiếp đơn vị gốc nếu nguyên liệu đã phát sinh dữ liệu kho
    static void guardEdit(MongoTemplate db, Ingredient item, String next) {
        if (item.id == null || Objects.equals(item.baseUnit, next)) return;
        var byItem = query(where("restaurantId").is(item.restaurantId).and("ingredientId").is(item.id));
        if (db.exists(byItem, Balance.class) || db.exists(byItem, Movement.class)
                || linked(db, item, "recipes") || linked(db, item, RECEIPTS)
                || linked(db, item, COUNTS) || linked(db, item, TRANSFERS)) {
            throw invalid("Nguyên liệu đã được sử dụng. Hãy dùng nút Đổi đơn vị.");
        }
    }

    // Quy đổi đồng bộ đơn vị gốc cho nguyên liệu trên tồn kho, công thức và ngưỡng
    static Ingredient convert(MongoTemplate db, Ingredient item, String from, String to) {
        if (!item.baseUnit.equals(from) || from.equalsIgnoreCase(to)) {
            throw invalid("Đơn vị gốc đã thay đổi hoặc trùng đơn vị đích. Vui lòng tải lại.");
        }
        int shift = power(from, to);
        if (linked(db, item, RECEIPTS, "DRAFT") || linked(db, item, COUNTS, "DRAFT", "PENDING_APPROVAL")
                || linked(db, item, TRANSFERS, "IN_TRANSIT")) {
            throw invalid("Hãy hoàn tất phiếu nhập, kiểm kê hoặc chuyển kho đang mở trước khi đổi đơn vị.");
        }
        List<String> branches = new ArrayList<>();
        var tenant = query(where("restaurantId").is(item.restaurantId));
        tenant.fields().include("_id");
        for (var branch : db.find(tenant, com.dineaura.branch.Branch.class)) branches.add(branch.getId());
        var pending = where("stockPendingBranch").in(branches).and("stockPlan." + item.id).exists(true);
        if (db.exists(query(pending), OrderItem.class)) throw invalid("Bếp đang chờ ghi kho. Vui lòng thử lại sau.");
        var key = query(where("restaurantId").is(item.restaurantId).and("ingredientId").is(item.id));
        List<Balance> balances = db.find(key, Balance.class);
        for (Balance stock : balances) {
            stock.quantity = amount(stock.quantity, shift);
            stock.avgCost = price(stock.avgCost, shift);
        }
        var using = where("restaurantId").is(item.restaurantId).and("lines.ingredientId").is(item.id);
        List<Recipe> recipes = db.find(query(using), Recipe.class);
        for (Recipe recipe : recipes) {
            for (Line line : recipe.lines) {
                if (item.id.equals(line.ingredientId)) line.quantity = amount(line.quantity, shift);
            }
        }
        if (item.originalUnit == null) item.originalUnit = from;
        item.minStock = amount(item.minStock, shift);
        item.purchaseFactor = amount(item.purchaseFactor, shift);
        item.baseUnit = to;
        // Check immutable history can still be presented losslessly before the first write.
        for (Movement row : db.find(key, Movement.class)) normalize(row, item);
        for (Balance stock : balances) db.save(stock);
        for (Recipe recipe : recipes) db.save(recipe);
        return db.save(item);
    }

    // Lấy bản đồ các nguyên liệu đã từng quy đổi đơn vị gốc trong nhà hàng
    private static Map<String, Ingredient> converted(MongoTemplate db, String restaurant) {
        var c = where("restaurantId").is(restaurant).and("originalUnit").ne(null);
        Map<String, Ingredient> items = new HashMap<>();
        for (Ingredient item : db.find(query(c), Ingredient.class)) items.put(item.id, item);
        return items;
    }

    // Gán nhãn đơn vị lịch sử cho các dòng phiếu cũ trước khi quy đổi đơn vị
    static void labelHistory(MongoTemplate db, String restaurant, List<Ticket> tickets) {
        Map<String, Ingredient> items = converted(db, restaurant);
        for (Ticket ticket : tickets) {
            for (Line line : ticket.lines) {
                Ingredient item = items.get(line.ingredientId);
                if (item != null && line.unit == null) line.unit = item.originalUnit;
            }
        }
    }

    // Chuẩn hóa danh sách biến động kho lịch sử về đơn vị gốc hiện tại
    static void normalizeHistory(MongoTemplate db, String restaurant, List<Movement> rows) {
        Map<String, Ingredient> items = converted(db, restaurant);
        for (Movement row : rows) {
            Ingredient item = items.get(row.ingredientId);
            if (item != null) normalize(row, item);
        }
    }

    // Quy đổi số lượng và đơn giá của một dòng biến động kho về đơn vị hiện tại
    private static void normalize(Movement row, Ingredient item) {
        int shift = power(row.unit == null ? item.originalUnit : row.unit, item.baseUnit);
        row.quantity = amount(row.quantity, shift);
        row.unitCost = price(row.unitCost, shift);
        row.unit = item.baseUnit;
    }
}
