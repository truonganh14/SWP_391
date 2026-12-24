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
import org.springframework.data.mongodb.core.query.Criteria;

@Service
@RequiredArgsConstructor
@Transactional
class TicketService {
    static final String RECEIPTS = "stock_receipts";
    static final String COUNTS = "stock_counts";
    static final String TRANSFERS = "stock_transfers";
    private final MongoTemplate db;
    private final StockLedger ledger;
    private final TenantService tenant;
    private final CatalogService catalog;

    // Lấy danh sách phiếu kho của chi nhánh theo loại chứng từ
    List<Ticket> list(String branch, String collection) {
        Branch own = ledger.branch(branch);
        Criteria filter = where("restaurantId").is(own.getRestaurantId());
        if (TRANSFERS.equals(collection)) {
            filter.orOperator(where("branchId").is(branch), where("toBranchId").is(branch));
        } else filter.and("branchId").is(branch);
        if (COUNTS.equals(collection)) filter.and("status").ne("CANCELLED");
        List<Ticket> result = db.find(query(filter), Ticket.class, collection);
        if (!RECEIPTS.equals(collection)) StockUnits.labelHistory(db, own.getRestaurantId(), result);
        return result;
    }

    // Khởi tạo phiếu kho mới cho chi nhánh với trạng thái ban đầu
    private Ticket create(Branch branch, String status) {
        Ticket ticket = new Ticket();
        ticket.id = UUID.randomUUID().toString();
        ticket.branchId = branch.getId();
        ticket.restaurantId = branch.getRestaurantId();
        ticket.startedAt = Instant.now();
        ticket.status = status;
        return ticket;
    }

    // Tìm phiếu kho theo chi nhánh, id và kiểm tra đúng trạng thái yêu cầu
    private Ticket find(String branch, String id, String collection, String status, String error) {
        Branch own = ledger.branch(branch);
        Ticket ticket = required(db.findOne(query(where("restaurantId").is(own.getRestaurantId())
                .and("branchId").is(branch).and("id").is(id)), Ticket.class, collection));
        check(status.equals(ticket.status), error);
        return ticket;
    }

    // Kiểm tra danh sách dòng nguyên liệu và đơn giá không âm hợp lệ
    private void priced(List<Line> lines) {
        validate(lines, "INVALID_FIELDS");
        for (Line line : lines) {
            catalog.ingredient(line.ingredientId);
            check(line.unitPrice != null && line.unitPrice >= 0, "INVALID_FIELDS");
        }
    }

    // Ghi nhận tồn đầu kỳ cho các nguyên liệu tại chi nhánh
    public String opening(String id, Ticket input) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Branch branch = ledger.branch(id);
        priced(input.lines);
        String ref = UUID.randomUUID().toString();
        for (Line line : input.lines) {
            ledger.post(branch, "OPENING", ref, line, line.quantity, null);
        }
        return ref;
    }

    // Ghi phiếu hủy hàng và trừ tồn kho khi lượng hủy không vượt tồn hiện tại
    public String waste(String id, Ticket input) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Branch branch = ledger.branch(id);
        validate(input.lines, "INVALID_FIELDS");
        String reason = name(input.reason);
        for (Line line : input.lines) {
            Balance balance = ledger.balance(branch, line.ingredientId);
            if (line.quantity.compareTo(balance.quantity) > 0) {
                throw ApiException.badRequest("INVALID_FIELDS", "Số lượng hủy vượt tồn kho của "
                        + catalog.ingredient(line.ingredientId).name + ".");
            }
        }
        String ref = UUID.randomUUID().toString();
        for (Line line : input.lines) {
            ledger.post(branch, "WASTE", ref, line, line.quantity.negate(), reason);
        }
        return ref;
    }

    // Tìm phiếu nhập kho đang ở trạng thái nháp của chi nhánh
    private Ticket draft(String branch, String id) {
        return find(branch, id, RECEIPTS, "DRAFT", "RECEIPT_ALREADY_CONFIRMED");
    }

    // Tạo hoặc cập nhật phiếu nhập kho nháp và giữ hệ số quy đổi theo từng dòng
    public Ticket receipt(String branch, String id, Ticket input) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Ticket ticket = id == null ? create(ledger.branch(branch), "DRAFT") : draft(branch, id);
        ticket.supplierId = catalog.supplier(input.supplierId).id;
        priced(input.lines);
        Map<String, Line> previous = new HashMap<>();
        if (ticket.lines != null) {
            for (Line old : ticket.lines) previous.put(old.ingredientId, old);
        }
        for (Line line : input.lines) {
            Ingredient item = catalog.ingredient(line.ingredientId);
            Line old = previous.get(item.id);
            line.purchaseFactor = old == null || old.purchaseFactor == null ? item.purchaseFactor : old.purchaseFactor;
            line.unit = old == null || old.unit == null ? item.purchaseUnit : old.unit;
            check(line.quantity.multiply(line.purchaseFactor).stripTrailingZeros().scale() <= 3, "INVALID_FIELDS");
        }
        ticket.lines = input.lines;
        return db.save(ticket, RECEIPTS);
    }

    // Xác nhận nhập kho vào sổ hoặc hủy phiếu nhập nháp
    public Ticket finishReceipt(String id, String ref, boolean confirm) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Ticket ticket = draft(id, ref);
        ticket.status = confirm ? "CONFIRMED" : "CANCELLED";
        if (confirm) {
            Branch branch = ledger.branch(id);
            ticket.confirmedAt = Instant.now();
            for (Line line : ticket.lines) {
                if (line.purchaseFactor == null || line.purchaseFactor.signum() <= 0) {
                    throw ApiException.badRequest("INVALID_FIELDS", "Hãy kiểm tra hệ số quy đổi và lưu lại nháp cũ trước khi xác nhận.");
                }
                ledger.post(branch, "IMPORT", ref, line, line.quantity.multiply(line.purchaseFactor), null);
            }
        }
        return db.save(ticket, RECEIPTS);
    }

    // Tạo phiếu kiểm kê mới chụp tồn sổ và giá vốn hiện tại của tất cả nguyên liệu
    public synchronized Ticket start(String id) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Branch branch = ledger.branch(id);
        var active = where("restaurantId").is(branch.getRestaurantId()).and("branchId").is(id)
                .and("status").in("DRAFT", "PENDING_APPROVAL");
        if (db.exists(query(active), COUNTS)) throw openCount();
        Ticket ticket = create(branch, "DRAFT");
        ticket.lines = new ArrayList<>();
        for (Ingredient item : catalog.ingredients()) {
            Line line = new Line();
            line.ingredientId = item.id;
            Balance stock = ledger.balance(branch, item.id);
            line.unit = item.baseUnit;
            line.bookQty = stock.quantity;
            line.unitPrice = stock.avgCost;
            ticket.lines.add(line);
        }
        check(!ticket.lines.isEmpty(), "INVALID_FIELDS");
        try {
            return db.insert(ticket, COUNTS);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            throw openCount();
        }
    }

    // Tạo lỗi xung đột khi chi nhánh đã có phiếu kiểm kê đang mở
    private ApiException openCount() {
        return ApiException.conflict("COUNT_ALREADY_OPEN", "Chi nhánh đã có phiếu đang kiểm kê hoặc chờ duyệt. Mở mục Kiểm kê để xử lý phiếu hiện có.");
    }

    // Cập nhật số lượng thực đếm và lý do cho phiếu kiểm kê nháp
    public Ticket count(String id, String ref, Ticket input) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Ticket ticket = find(id, ref, COUNTS, "DRAFT", "COUNT_CLOSED");
        ticket.reason = name(input.reason);
        check(input.lines != null && input.lines.size() == ticket.lines.size(), "INVALID_FIELDS");
        Map<String, BigDecimal> amounts = new HashMap<>();
        for (Line line : input.lines) {
            check(line != null && line.quantity != null && line.quantity.signum() >= 0, "INVALID_FIELDS");
            amounts.put(line.ingredientId, line.quantity);
        }
        for (Line line : ticket.lines) {
            line.quantity = amounts.get(line.ingredientId);
            check(line.quantity != null, "INVALID_FIELDS");
        }
        return db.save(ticket, COUNTS);
    }

    // Chuyển phiếu kiểm kê nháp sang trạng thái đã hủy và ghi nhật ký
    public Ticket cancelCount(String id, String ref) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Ticket ticket = find(id, ref, COUNTS, "DRAFT", "COUNT_CLOSED");
        ticket.status = "CANCELLED";
        db.save(ticket, COUNTS);
        ledger.auditCountCancellation(ticket);
        return ticket;
    }

    // Gửi hoặc duyệt phiếu kiểm kê để chốt điều chỉnh tồn kho
    public Ticket submit(String id, String ref, boolean approve) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Ticket ticket = find(id, ref, COUNTS, approve ? "PENDING_APPROVAL" : "DRAFT", "COUNT_CLOSED");
        BigDecimal book = BigDecimal.ZERO;
        BigDecimal difference = BigDecimal.ZERO;
        boolean unpriced = false;
        for (Line line : ticket.lines) {
            check(line.quantity != null, "INVALID_FIELDS");
            BigDecimal cost = BigDecimal.valueOf(line.unitPrice);
            book = book.add(line.bookQty.multiply(cost));
            BigDecimal change = line.quantity.subtract(line.bookQty).abs();
            if (change.signum() != 0 && cost.signum() == 0) unpriced = true;
            difference = difference.add(change.multiply(cost));
        }
        if (!approve && (unpriced || needsApproval(difference, book))) {
            ticket.status = "PENDING_APPROVAL";
            return db.save(ticket, COUNTS);
        }
        if (approve) ticket.approvedBy = tenant.getCurrentUserId();
        Branch branch = ledger.branch(id);
        for (Line line : ticket.lines) {
            BigDecimal delta = line.quantity.subtract(line.bookQty);
            line.unitPrice = null;
            if (delta.signum() != 0) ledger.post(branch, "ADJUST", ref, line, delta, ticket.reason);
        }
        ticket.status = "CONFIRMED";
        return db.save(ticket, COUNTS);
    }

    // Tạo phiếu chuyển kho và trừ tồn tại chi nhánh gửi
    public Ticket transfer(String id, Ticket input) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Branch branch = ledger.branch(id);
        Ticket ticket = create(branch, "IN_TRANSIT");
        check(!id.equals(input.toBranchId), "INVALID_FIELDS");
        var target = where("restaurantId").is(ticket.restaurantId).and("id").is(input.toBranchId)
                .and("isDeleted").ne(true).and("isActive").is(true);
        ticket.toBranchId = required(db.findOne(query(target), Branch.class)).getId();
        validate(input.lines, "INVALID_FIELDS");
        ticket.lines = input.lines;
        for (Line line : ticket.lines) {
            Balance stock = ledger.balance(branch, line.ingredientId);
            if (line.quantity.compareTo(stock.quantity) > 0) {
                Ingredient item = catalog.ingredient(line.ingredientId);
                throw ApiException.badRequest("INVALID_FIELDS", item.name + ": tồn kho hiện có "
                        + stock.quantity.toPlainString() + " " + item.baseUnit + ", không đủ để chuyển.");
            }
            line.unitPrice = stock.avgCost;
            line.unit = catalog.ingredient(line.ingredientId).baseUnit;
            line.receivedQty = null;
            ledger.post(branch, "TRANSFER_OUT", ticket.id, line, line.quantity.negate(), null);
        }
        return db.insert(ticket, TRANSFERS);
    }

    // Xác nhận nhận hàng chuyển kho hoặc hủy phiếu để hoàn tồn về nơi gửi
    public Ticket receive(String ref, Ticket input, boolean cancel) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        String own = tenant.getCurrentRestaurantId();
        Ticket ticket = required(db.findOne(query(where("restaurantId").is(own).and("id").is(ref)),
                Ticket.class, TRANSFERS));
        Branch branch = ledger.branch(cancel ? ticket.branchId : ticket.toBranchId);
        check("IN_TRANSIT".equals(ticket.status), "TRANSFER_NOT_IN_TRANSIT");
        Map<String, BigDecimal> received = new HashMap<>();
        if (!cancel) {
            check(input.lines != null && input.lines.size() == ticket.lines.size(), "INVALID_FIELDS");
            for (Line line : input.lines) {
                check(line != null, "INVALID_FIELDS");
                received.put(line.ingredientId, line.quantity);
            }
        }
        for (Line line : ticket.lines) {
            BigDecimal qty = cancel ? line.quantity : received.get(line.ingredientId);
            check(qty != null && qty.signum() >= 0 && qty.compareTo(line.quantity) <= 0, "INVALID_FIELDS");
            line.receivedQty = qty;
            ledger.post(branch, "TRANSFER_IN", ref, line, qty, cancel ? "Hoàn chuyển" : null);
            if (qty.compareTo(line.quantity) < 0) {
                var source = where("restaurantId").is(own).and("id").is(ticket.branchId);
                Branch sender = required(db.findOne(query(source), Branch.class));
                BigDecimal missing = line.quantity.subtract(qty);
                // Reclassify the shortage without deducting it twice.
                ledger.post(sender, "ADJUST", ref, line, missing, "Hoàn phần chuyển thiếu");
                ledger.post(sender, "WASTE", ref, line, missing.negate(), "Thiếu khi nhận");
            }
        }
        ticket.status = cancel ? "CANCELLED" : "RECEIVED";
        return db.save(ticket, TRANSFERS);
    }
}
