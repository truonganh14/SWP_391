package com.dineaura.order;

import com.dineaura.common.ApiException;
import com.dineaura.common.PageResult;
import com.dineaura.customer.SessionMutationLock;
import com.dineaura.inventory.StockLock;
import com.dineaura.order.dto.KitchenTicket;
import com.dineaura.order.dto.HistoryFilter;
import com.dineaura.order.dto.OrderCard;
import com.dineaura.order.dto.OrderDetail;
import com.dineaura.order.dto.StaffUpdateItemRequest;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.security.AuthUser;
import com.dineaura.table.Table;
import com.dineaura.table.TableRepository;
import com.dineaura.tasknotif.TaskNotifService;
import com.dineaura.tasknotif.TaskNotifType;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * WF4 - Xu ly don phia nha hang (nhan vien + bep).
 *
 * Nhan vien (trang "Don theo ban", "Lich su don"):
 *   activeOrders  - don chua thanh toan cua chi nhanh
 *   confirm       - duyet don: mon pending -> confirmed, tru kho ngay; kho khong du thi tu choi (BR5-9, BR5-39)
 *   updateItem    - sua so luong / ghi chu mon chua nau
 *   cancelItem    - huy mon chua nau
 *   history       - lich su don theo ngay, co phan trang
 * Bep (trang "Man hinh bep"):
 *   kitchenQueue  - mon da duyet / dang nau / da xong, dat truoc len truoc
 *   moveStatus    - doi trang thai dung thu tu confirmed -> cooking -> ready -> served
 *
 * Moi thay doi deu goi events.send(...) de nhan vien, bep va khach cung ban thay ngay.
 */
@Service
@RequiredArgsConstructor
public class OrderService {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    /** Cac trang thai con hien tren man bep. */
    private static final Set<String> ON_KITCHEN_SCREEN = Set.of(
            OrderItemStatus.CONFIRMED, OrderItemStatus.COOKING, OrderItemStatus.READY);

    private final BranchAccess branchAccess;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final TableRepository tableRepository;
    private final TaskNotifService taskNotifService;
    private final OrderEvents events;
    private final OrderStockService orderStock;

    // ================================================================ nhan vien

    // Trang Don theo ban: don chua thanh toan cua chi nhanh
    public List<OrderCard> activeOrders(AuthUser me, String branchId) {
        branchAccess.check(me, branchId);
        return toCards(orderRepository.findByBranchIdAndIsPaidFalseOrderByCreatedAtAsc(branchId));
    }

    // Nut Duyet don: khoa phien ban + khoa kho roi duyet
    public OrderCard confirm(AuthUser me, String branchId, String orderId) {
        branchAccess.check(me, branchId);
        return withSession(branchId, orderId, () -> StockLock.within(branchId, () -> confirmOrder(me, branchId, orderId)));
    }

    // Duyet don: kiem tra du kho, mon pending -> confirmed, tru kho, bao bep (chuong)
    private OrderCard confirmOrder(AuthUser me, String branchId, String orderId) {
        Order order = openOrder(branchId, orderId);
        List<OrderItem> items = orderItemRepository.findByOrderId(orderId);
        List<OrderItem> pending = items.stream()
                .filter(i -> OrderItemStatus.PENDING.equals(i.getStatus())).toList();
        if (pending.isEmpty()) {
            throw ApiException.badRequest("NOTHING_TO_CONFIRM", "Don khong con mon nao cho duyet.");
        }
        orderStock.requireStock(order, pending, false);
        pending.forEach(i -> {
            i.setStatus(OrderItemStatus.CONFIRMED);
            i.setUpdatedBy(me.name());
        });
        orderItemRepository.saveAll(pending);
        order.setStaffId(me.id());
        orderRepository.save(order);
        pending.forEach(i -> orderStock.syncStock(me, order, i));

        events.send(SocketEvents.ORDER_CONFIRM, order);
        taskNotifService.resolve(TaskNotifType.NEW_ORDER, orderId, me);
        return toCards(List.of(order)).get(0);
    }

    // Staff sua so luong / ghi chu mon chua nau
    public OrderCard updateItem(AuthUser me, String branchId, String itemId, StaffUpdateItemRequest req) {
        return changeItem(me, branchId, itemId, SocketEvents.ORDER_UPDATE, item -> {
            if (req.quantity() != null) item.setQuantity(req.quantity());
            if (req.note() != null) item.setNote(req.note());
        });
    }

    /** Mon bi huy van nam trong don (trang thai "cancelled") de tra cuu, nhung khong tinh tien. */
    public OrderCard cancelItem(AuthUser me, String branchId, String itemId) {
        return changeItem(me, branchId, itemId, SocketEvents.ORDER_CANCEL,
                item -> item.setStatus(OrderItemStatus.CANCELLED));
    }

    // Lich su don theo ngay (khong loc)
    public PageResult<OrderCard> history(AuthUser me, String branchId, LocalDate date, Integer page, Integer limit) {
        return history(me, branchId, date, HistoryFilter.NONE, page, limit);
    }

    /** Lich su theo ngay; co loc (ban / da tra / ten khach) thi loc tren ca ngay roi moi phan trang (BR4-20). */
    public PageResult<OrderCard> history(AuthUser me, String branchId, LocalDate date, HistoryFilter filter,
                                         Integer page, Integer limit) {
        branchAccess.check(me, branchId);
        LocalDate day = date == null ? LocalDate.now(VN) : date;
        Instant from = day.atStartOfDay(VN).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(VN).toInstant();
        int p = PageResult.safePage(page);
        int l = PageResult.safeLimit(limit);
        if (filter == null || filter.isEmpty()) {
            Page<Order> result = orderRepository.findByBranchIdAndCreatedAtBetweenOrderByCreatedAtDesc(branchId,
                    from, to, PageRequest.of(p - 1, l));
            return new PageResult<>(toCards(result.getContent()), result.getTotalElements(), p, l);
        }
        List<OrderCard> matched = toCards(
                orderRepository.findAllByBranchIdAndCreatedAtBetweenOrderByCreatedAtDesc(branchId, from, to)).stream()
                .filter(filter::matches)
                .toList();
        int start = Math.min((p - 1) * l, matched.size());
        return new PageResult<>(matched.subList(start, Math.min(start + l, matched.size())), matched.size(), p, l);
    }

    /** Chi tiet 1 don cua chi nhanh: mon, nguoi dat, tien truoc thue, thue (BR4-20). */
    public OrderDetail detail(AuthUser me, String branchId, String orderId) {
        branchAccess.check(me, branchId);
        Order order = findOrder(branchId, orderId);
        OrderCard card = toCards(List.of(order)).get(0);
        List<String> guests = card.items().stream().map(OrderItem::getCreatedBy)
                .filter(n -> n != null && !n.isBlank()).distinct().toList();
        return new OrderDetail(card.orderId(), card.tableId(), card.tableName(), card.createdAt(),
                order.getSubtotal(), order.getTaxAmount(), card.total(), card.isPaid(), card.note(), guests, card.items());
    }

    // ================================================================ bep

    // Man bep: mon da duyet / dang nau / nau xong, cu nhat truoc
    public List<KitchenTicket> kitchenQueue(AuthUser me, String branchId) {
        branchAccess.check(me, branchId);
        return toCards(orderRepository.findByBranchIdAndIsPaidFalseOrderByCreatedAtAsc(branchId)).stream()
                .flatMap(card -> card.items().stream()
                        .filter(i -> ON_KITCHEN_SCREEN.contains(i.getStatus()))
                        .map(i -> ticket(i, card.orderId(), card.tableName(), card.createdAt())))
                .sorted(Comparator.comparing(KitchenTicket::orderedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /** Chi duoc di tien dung 1 buoc (khong nhay coc, khong quay lui). Nhan vien dung de bao "da mang ra". */
    public KitchenTicket moveStatus(AuthUser me, String branchId, String itemId, String newStatus) {
        branchAccess.check(me, branchId);
        OrderItem item = findItem(itemId);
        Order order = findOrder(branchId, item.getOrderId());

        String status = newStatus.trim().toLowerCase();
        if (!OrderItemStatus.canMove(item.getStatus(), status)) {
            throw ApiException.badRequest("INVALID_STATUS",
                    "Khong the chuyen mon tu '" + item.getStatus() + "' sang '" + status + "'.");
        }
        item.setStatus(status);
        item.setUpdatedBy(me.name());
        if (OrderItemStatus.COOKING.equals(status)) {
            // Mon duyet truoc khi doi luat thi tru kho luc nay; mon da tru luc duyet thi khong ghi them.
            orderStock.syncStock(me, order, item);
        } else {
            orderItemRepository.save(item);
        }
        events.send(SocketEvents.ORDER_STATUS, order, item.getId(), status);

        String tableName = tableRepository.findById(order.getTableId()).map(Table::getName).orElse("");
        if (OrderItemStatus.READY.equals(status)) {
            // Mon nau xong -> bao nhan vien mang ra ban.
            taskNotifService.add(TaskNotifType.ORDER_READY,
                    "Bàn " + tableName + ": " + item.getNameSnapshot() + " x" + item.getQuantity() + " chờ mang ra.",
                    item.getId(), "/orders", order.getRestaurantId(), branchId, false);
        } else if (OrderItemStatus.SERVED.equals(status)) {
            taskNotifService.resolve(TaskNotifType.ORDER_READY, item.getId(), me);
        }
        return ticket(item, order.getId(), tableName, order.getCreatedAt());
    }

    // ================================================================ dung chung

    /** Sua 1 mon chua nau (pending/confirmed) cua don chua thanh toan, roi tinh lai tien va bao realtime. */
    private OrderCard changeItem(AuthUser me, String branchId, String itemId, String event,
                                 Consumer<OrderItem> change) {
        branchAccess.check(me, branchId);
        return withSession(branchId, findItem(itemId).getOrderId(),
                () -> StockLock.within(branchId, () -> changeItemOfOrder(me, branchId, itemId, event, change)));
    }

    // Sua / huy mon: kiem tra kho khi tang, ghi so kho mon da duyet, bao cac ban tai lai thuc don
    private OrderCard changeItemOfOrder(AuthUser me, String branchId, String itemId, String event,
                                        Consumer<OrderItem> change) {
        OrderItem item = findItem(itemId);
        item.requireEditable();
        Order order = openOrder(branchId, item.getOrderId());

        String before = item.getStatus();
        int quantity = item.getQuantity();
        change.accept(item);
        int added = OrderItemStatus.CANCELLED.equals(item.getStatus()) ? 0 : item.getQuantity() - quantity;
        if (added > 0) {
            OrderItem extra = new OrderItem();
            extra.setMenuItemId(item.getMenuItemId());
            extra.setNameSnapshot(item.getNameSnapshot());
            extra.setQuantity(added);
            orderStock.requireStock(order, List.of(extra), OrderItemStatus.PENDING.equals(before));
        }
        item.setUpdatedBy(me.name());
        orderItemRepository.save(item);
        order.recalculate(orderItemRepository.findByOrderId(order.getId()));
        orderRepository.save(order);
        // Mon da duyet da tru kho: doi so luong thi tru them / cong tra, huy thi cong tra het (BR5-40).
        if (OrderItemStatus.CONFIRMED.equals(before)) orderStock.syncStock(me, order, item);

        events.send(event, order, itemId, null);
        orderStock.notifyPortionsChanged(order, item);
        return toCards(List.of(order)).get(0);
    }

    /** Khong chay chong voi khach sua don, thu tien hay chuyen ban cua cung phien (NFR-4). */
    private OrderCard withSession(String branchId, String orderId, Supplier<OrderCard> work) {
        String sessionId = openOrder(branchId, orderId).getGuestSessionId();
        return sessionId == null ? work.get() : SessionMutationLock.within(sessionId, work);
    }

    // Tim mon trong don, khong co thi 404
    private OrderItem findItem(String itemId) {
        return orderItemRepository.findById(itemId)
                .orElseThrow(() -> ApiException.notFound("ORDER_ITEM_NOT_FOUND", "Order item not found"));
    }

    // Tim don thuoc chi nhanh, khac chi nhanh thi 404
    private Order findOrder(String branchId, String orderId) {
        return orderRepository.findById(orderId)
                .filter(o -> branchId.equals(o.getBranchId()))
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found"));
    }

    /** Don phai thuoc chi nhanh va chua thanh toan thi moi duoc sua. */
    private Order openOrder(String branchId, String orderId) {
        Order order = findOrder(branchId, orderId);
        if (Boolean.TRUE.equals(order.getIsPaid())) {
            throw ApiException.badRequest("ORDER_PAID", "Don da thanh toan, khong the sua.");
        }
        return order;
    }

    /** Don + mon + ten ban, gom 1 lan query cho moi loai. */
    private List<OrderCard> toCards(List<Order> orders) {
        if (orders.isEmpty()) return List.of();
        Map<String, List<OrderItem>> itemsByOrder = orderItemRepository.groupByOrder(orders);
        Map<String, String> tableNames = tableNames(orders);
        return orders.stream()
                .map(o -> new OrderCard(o.getId(), o.getTableId(), tableNames.get(o.getTableId()), o.getCreatedAt(),
                        o.getTotal(), o.getIsPaid(), o.getNote(), itemsByOrder.getOrDefault(o.getId(), List.of())))
                .toList();
    }

    // Ten ban cua cac don (hien tren the don)
    private Map<String, String> tableNames(List<Order> orders) {
        return tableRepository.findAllById(orders.stream().map(Order::getTableId).distinct().toList()).stream()
                .collect(Collectors.toMap(Table::getId, Table::getName));
    }

    // Doi 1 mon thanh the bep
    private static KitchenTicket ticket(OrderItem item, String orderId, String tableName, Instant orderCreatedAt) {
        return new KitchenTicket(item.getId(), orderId, tableName, item.getNameSnapshot(), item.getQuantity(),
                item.getNote(), item.getStatus(), item.getCreatedAt() != null ? item.getCreatedAt() : orderCreatedAt);
    }
}
