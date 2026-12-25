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

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.branch.Branch;
import com.dineaura.security.CurrentUser;
import org.springframework.context.ApplicationEventPublisher;

@Service
@RequiredArgsConstructor
class StockLedger {
    private final MongoTemplate db;
    private final TenantService tenant;
    private final AuditLogWriter audit;
    private final ApplicationEventPublisher events;

    // Xác thực quyền truy cập chi nhánh và trả về thông tin chi nhánh
    Branch branch(String id) {
        try {
            return tenant.requireBranchForUser(CurrentUser.require(), id);
        } catch (ApiException denied) {
            if (denied.getStatus() != org.springframework.http.HttpStatus.FORBIDDEN) throw denied;
            throw ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh.");
        }
    }

    // Ghi nhật ký hệ thống khi hủy phiếu kiểm kê nháp
    void auditCountCancellation(Ticket ticket) {
        audit.record(tenant.resolveContextForUser(CurrentUser.require()), branch(ticket.branchId),
                "inventory", "CANCEL_COUNT", "Hủy nháp kiểm kê", "stock_count", ticket.id, ticket.id,
                Map.of("status", "DRAFT"), Map.of("status", ticket.status));
    }

    // Lấy bản ghi tồn kho hiện tại của nguyên liệu tại chi nhánh hoặc khởi tạo mặc định
    Balance balance(Branch branch, String id) {
        String key = branch.getId() + ":" + id;
        Balance stock = db.findById(key, Balance.class);
        if (stock != null) return stock;
        stock = new Balance();
        stock.id = key;
        stock.branchId = branch.getId();
        stock.restaurantId = branch.getRestaurantId();
        stock.ingredientId = id;
        return stock;
    }

    // Ghi bút toán sổ kho, cập nhật tồn, giá vốn bình quân, cảnh báo và nhật ký
    void post(Branch branch, String type, String ref, Line line, BigDecimal delta, String reason) {
        post(branch, type, ref, line, delta, reason, "");
    }

    /** {@code suffix} phan biet cac dong dieu chinh sau cua cung mot mon trong don (INV5-2). */
    void post(Branch branch, String type, String ref, Line line, BigDecimal delta, String reason, String suffix) {
        Ingredient item = required(db.findOne(query(where("restaurantId").is(branch.getRestaurantId())
                .and("id").is(line.ingredientId).and("isDeleted").is(false)), Ingredient.class));
        Balance stock = balance(branch, item.id);
        BigDecimal before = stock.quantity;
        if ("OPENING".equals(type)) {
            check(!db.exists(query(where("id").is(stock.id)), Balance.class), "OPENING_ALREADY_SET");
        }
        if (line.unitPrice != null && delta.signum() > 0) {
            BigDecimal price = BigDecimal.valueOf(line.unitPrice);
            BigDecimal total = price.multiply("IMPORT".equals(type) ? line.quantity : delta);
            stock.avgCost = average(before, stock.avgCost, delta, total);
        }
        check(delta.stripTrailingZeros().scale() <= 3, "INVALID_FIELDS");
        stock.quantity = before.add(delta);
        Movement entry = movement(stock, type, ref, delta, reason);
        entry.id = type + ":" + ref + suffix + ":" + stock.ingredientId;
        if ("IMPORT".equals(type)) {
            entry.unitCost = BigDecimal.valueOf(line.unitPrice)
                    .divide(line.purchaseFactor, 0, java.math.RoundingMode.HALF_UP).longValueExact();
        }
        entry.unit = item.baseUnit;
        db.insert(entry);
        boolean low = stock.quantity.compareTo(item.minStock) < 0;
        boolean notify = low && !stock.lowStockNotified;
        stock.lowStockNotified = low;
        db.save(stock);
        audit.record(tenant.resolveContextForUser(CurrentUser.require()), branch, "inventory", type, item.name, "ingredient",
                item.id, item.name, Map.of("quantity", before), Map.of("quantity", stock.quantity));
        events.publishEvent(new StockChange(stock, item.name, notify));
    }

    // Tạo đối tượng biến động sổ kho từ thông tin tồn và giao dịch
    private Movement movement(Balance stock, String type, String ref, BigDecimal delta, String reason) {
        Movement entry = new Movement();
        entry.id = type + ":" + ref + ":" + stock.ingredientId;
        entry.restaurantId = stock.restaurantId;
        entry.branchId = stock.branchId;
        entry.ingredientId = stock.ingredientId;
        entry.type = type;
        entry.quantity = delta;
        entry.unitCost = stock.avgCost;
        entry.refType = "CONSUME".equals(type) || "RETURN".equals(type) ? "ORDER_ITEM" : type;
        entry.refId = ref;
        entry.reason = reason;
        entry.createdBy = tenant.getCurrentUserId();
        entry.createdAt = Instant.now();
        return entry;
    }
}

record StockChange(Balance balance, String name, boolean alert) {}
