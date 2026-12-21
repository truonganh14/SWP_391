package com.dineaura.customer;

import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.customer.dto.CreateOrderRequest;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.customer.dto.UpdateOrderItemsRequest;
import com.dineaura.inventory.InventoryService;
import com.dineaura.inventory.StockLock;
import com.dineaura.order.OrderStockService;
import com.dineaura.order.Order;
import com.dineaura.order.OrderItem;
import com.dineaura.order.OrderItemStatus;
import com.dineaura.order.OrderItemRepository;
import com.dineaura.order.OrderRepository;
import com.dineaura.order.OrderEvents;
import com.dineaura.payment.PaymentRepository;
import com.dineaura.table.Table;
import com.dineaura.table.TableRepository;
import com.dineaura.table.TableStatusService;
import com.dineaura.table.TableStatusTrigger;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.tasknotif.TaskNotifService;
import com.dineaura.tasknotif.TaskNotifType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Khach dat mon tai ban. Moi lan dat la mot Order (gom nhieu OrderItem); cac Order cung
 * phien ngoi ban duoc cong don khi thanh toan. Gia/thue duoc snapshot luc dat.
 */
@Service
@RequiredArgsConstructor
public class CustomerOrderService {
    private final BranchOpenCheck guard;
    private final CustomerService customerService;
    private final CustomerMenuService menuService;
    private final GuestSessionRepository sessionRepository;
    private final GuestRepository guestRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final TableRepository tableRepository;
    private final TaskNotifService taskNotifService;
    private final OrderEvents events;
    private final ObjectMapper objectMapper;
    private final SessionCartService cartService;
    private final PaymentRepository payments;
    private final TableStatusService tableStatus;
    private final InventoryService inventory;
    private final OrderStockService orderStock;

    // Khach dat mon: khoa phien ban + khoa kho chi nhanh roi tao don (2 ban dat cung luc chay lan luot)
    public Order create(GuestPrincipal guest, String restaurantId, String branchId, CreateOrderRequest req) {
        return SessionMutationLock.within(guest.sessionId(), () -> {
            requireUnpaidSession(guest);
            // Cac ban cung chi nhanh dat lan luot de khong cung lay mot phan nguyen lieu (BR5-38).
            return StockLock.within(branchId, () -> createOrder(guest, restaurantId, branchId, req));
        });
    }

    // Tao don cho duyet: kiem tra het mon, du kho, luu don, xoa mon da dat khoi gio, bao Staff don moi
    private Order createOrder(GuestPrincipal guest, String restaurantId, String branchId, CreateOrderRequest req) {
        guard.activeBranchOf(restaurantId, branchId);
        // Ban lay tu phien cua token, khong tin ban client gui len.
        GuestSession session = currentSession(guest);
        if (!branchId.equals(session.getBranchId()) || !restaurantId.equals(session.getRestaurantId())) {
            throw ApiException.notFound("TABLE_NOT_FOUND", CustomerService.INVALID_TABLE_MESSAGE);
        }
        String tableId = session.getTableId();
        // tableId trong body la tuy chon (giu cho frontend cu); neu gui thi phai khop phien.
        if (!Ids.blank(req.tableId()) && !req.tableId().trim().equals(tableId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ALLOW_UPDATE",
                    "You can only order for the table of your session");
        }
        Table table = customerService.activeTableOf(branchId, tableId);
        var previousTableStatus = tableStatus.captureSingleTableStatus(table);

        List<OrderItem> items = toOrderItems(guest, session, req);
        // Tinh tong theo nguyen lieu, ke ca cac mon dung chung nguyen lieu va phan ban khac dang cho duyet (BR5-38).
        Map<String, Integer> portions = new HashMap<>();
        Map<String, String> names = new HashMap<>();
        items.forEach(i -> {
            portions.merge(i.getMenuItemId(), i.getQuantity(), Integer::sum);
            names.put(i.getMenuItemId(), i.getNameSnapshot());
        });
        inventory.requireStock(restaurantId, branchId, portions, true, names);

        Order order = new Order();
        order.setRestaurantId(restaurantId);
        order.setBranchId(branchId);
        order.setTableId(tableId);
        order.setGuestSessionId(session.getId());
        order.setNote(req.note());
        order.recalculate(items);
        order.setIsSeed(guest.seeding() ? true : null);
        order = orderRepository.save(order);

        String orderId = order.getId();
        items.forEach(i -> i.setOrderId(orderId));
        orderItemRepository.saveAll(items);
        menuService.notifyQuotaStatus(restaurantId, branchId, menuItemIds(items));
        inventory.notifyPortionsChanged(restaurantId, branchId, menuItemIds(items));

        table.setIsAvailable(false);
        Table updatedTable = tableRepository.save(table);
        session.setHasOrder(true);
        sessionRepository.save(session);
        tableStatus.publishTableChanged(updatedTable, previousTableStatus, TableStatusTrigger.ORDER_CREATED);

        events.send(SocketEvents.ORDER_CREATE, order);
        // Tru cac mon vua dat khoi gio chung cua ban (cac may khac nhan cart:updated).
        cartService.removeOrdered(session.getId(), guest.guestName(), items.stream()
                .collect(Collectors.toMap(OrderItem::getMenuItemId, OrderItem::getQuantity, Integer::sum)));
        taskNotifService.add(TaskNotifType.NEW_ORDER, "Bàn " + table.getName() + " có đơn chờ duyệt.",
                order.getId(), "/orders", restaurantId, branchId, guest.seeding());
        return order;
    }

    /** Doi cac mon khach gui thanh OrderItem: kiem tra con ban, con suat; ten, gia, thue lay tu thuc don. */
    private List<OrderItem> toOrderItems(GuestPrincipal guest, GuestSession session, CreateOrderRequest req) {
        String branchId = session.getBranchId();
        Map<String, MenuItemView> menu = menuService
                .branchMenu(session.getRestaurantId(), branchId, true, CustomerMenuService.Filter.NONE).stream()
                .collect(Collectors.toMap(MenuItemView::id, Function.identity()));
        Set<String> soldOut = menuService.soldOutToday(branchId);
        Set<String> checkedNames = new HashSet<>();
        Map<String, Integer> requestedByItem = new HashMap<>();

        List<OrderItem> items = new ArrayList<>();
        for (CreateOrderRequest.Item it : req.orderItems()) {
            MenuItemView m = menu.get(it.menuItemId());
            if (m == null) {
                throw ApiException.badRequest("MENU_ITEM_NOT_FOUND", "Menu item not found");
            }
            // Cung mot mon co the nam o nhieu dong: cong don roi moi so voi so suat con lai.
            requireAvailable(m, soldOut, requestedByItem.merge(m.id(), it.quantity(), Integer::sum));
            String createdBy = requireGuestName(session.getId(), it.createdBy(), checkedNames);
            items.add(newItem(m, it, createdBy, guest.seeding()));
        }
        return items;
    }

    // Chan mon het mon / het suat / vuot so suat con lai
    private static void requireAvailable(MenuItemView m, Set<String> soldOut, int requested) {
        if (soldOut.contains(m.id()) || m.isSoldOut() || m.quotaExhausted()) {
            throw ApiException.badRequest("MENU_ITEM_SOLD_OUT", "Menu item " + m.name() + " is sold out");
        }
        if (m.remainingServings() != null && requested > m.remainingServings()) {
            throw ApiException.badRequest("MENU_ITEM_INSUFFICIENT_STOCK",
                    "Món " + m.name() + " chỉ còn " + m.remainingServings() + " suất.");
        }
    }

    // Tao 1 mon trong don, chup ten / gia / thue luc dat (snapshot)
    private static OrderItem newItem(MenuItemView m, CreateOrderRequest.Item it, String createdBy, boolean seeding) {
        OrderItem oi = new OrderItem();
        oi.setMenuItemId(m.id());
        oi.setNameSnapshot(m.name());
        oi.setPriceSnapshot(m.price());
        oi.setTaxRateSnapshot(m.taxRate());
        oi.setQuantity(it.quantity());
        oi.setNote(it.note());
        oi.setCreatedBy(createdBy);
        oi.setIsSeed(seeding ? true : null);
        return oi;
    }

    // Lay danh sach id mon cua cac dong don
    private static Set<String> menuItemIds(List<OrderItem> items) {
        return items.stream().map(OrderItem::getMenuItemId)
                .filter(id -> id != null && !id.isBlank())
                .collect(Collectors.toSet());
    }

    /** Cac don cua phien hien tai kem mon (theo phien, vi phien co the da chuyen ban); null neu chua co don. */
    public Map<String, Object> ordersOfSession(GuestPrincipal guest) {
        List<Order> orders = orderRepository.findByGuestSessionIdOrderByCreatedAtAsc(guest.sessionId());
        if (orders.isEmpty()) {
            return null;
        }
        Map<String, List<OrderItem>> itemsByOrder = orderItemRepository.groupByOrder(orders);

        List<Map<String, Object>> list = new ArrayList<>();
        double finalTotal = 0;
        for (Order o : orders) {
            Map<String, Object> m = objectMapper.convertValue(o, new TypeReference<LinkedHashMap<String, Object>>() {
            });
            m.put("orderItems", itemsByOrder.getOrDefault(o.getId(), List.of()));
            list.add(m);
            finalTotal += o.getTotal() == null ? 0 : o.getTotal();
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("order", list);
        data.put("finalTotalPrice", finalTotal);
        return data;
    }

    /** Khach chi duoc giam so luong / sua ghi chu cua mon chua nau; giam ve 0 la huy mon. */
    public Order updateItems(GuestPrincipal guest, String orderId, UpdateOrderItemsRequest req) {
        return SessionMutationLock.within(guest.sessionId(), () -> {
            requireUnpaidSession(guest);
            return updateOrderItems(guest, orderId, req);
        });
    }

    // Khach sua so luong / huy mon: chi mon chua nau; mon da duyet thi cong tra kho
    private Order updateOrderItems(GuestPrincipal guest, String orderId, UpdateOrderItemsRequest req) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("NOT_FOUND", "Order not found"));
        requireOwnSession(guest, order);

        Map<String, OrderItem> current = orderItemRepository.findByOrderId(orderId).stream()
                .collect(Collectors.toMap(OrderItem::getId, Function.identity()));
        Set<String> checkedNames = new HashSet<>();
        List<OrderItem> changed = new ArrayList<>();
        List<OrderItem> confirmed = new ArrayList<>();
        // Kiem tra het truoc roi moi luu, de khong sua mot nua khi gap loi.
        for (UpdateOrderItemsRequest.Item it : req.orderItems()) {
            String updatedBy = requireGuestName(guest.sessionId(), it.updatedBy(), checkedNames);
            OrderItem oi = current.get(it.orderItemId());
            if (oi == null) {
                throw ApiException.notFound("NOT_FOUND", "Order item with ID " + it.orderItemId() + " not found");
            }
            oi.requireEditable();
            if (OrderItemStatus.CONFIRMED.equals(oi.getStatus())) confirmed.add(oi);
            if (it.quantity() != null && it.quantity() >= oi.getQuantity()) {
                throw ApiException.badRequest("INVALID_FIELDS", "Quantity for order item " + oi.getId()
                        + " can only be decreased (current: " + oi.getQuantity() + ", requested: " + it.quantity() + ")");
            }
            // So luong 0 = khach huy mon: xoa mem (giu mon voi trang thai cancelled, khong tinh tien), giong nhan vien huy.
            if (it.quantity() != null && it.quantity() == 0) oi.setStatus(OrderItemStatus.CANCELLED);
            else if (it.quantity() != null) oi.setQuantity(it.quantity());
            if (it.note() != null) oi.setNote(it.note());
            oi.setUpdatedBy(updatedBy);
            changed.add(oi);
        }
        orderItemRepository.saveAll(changed);
        order.recalculate(new ArrayList<>(current.values()));
        Order saved = orderRepository.save(order);
        menuService.notifyQuotaStatus(order.getRestaurantId(), order.getBranchId(), menuItemIds(changed));
        // Mon da duyet da tru kho: khach giam hoac huy thi cong tra phan bo di (BR5-40).
        confirmed.forEach(oi -> orderStock.syncStockForGuest(order, oi));

        inventory.notifyPortionsChanged(order.getRestaurantId(), order.getBranchId(), menuItemIds(changed));
        events.send(SocketEvents.ORDER_UPDATE, saved);
        return saved;
    }

    /**
     * BR4-21: khach bam "Da nhan" o mon da mang ra. Chi ghi receivedAt (bam lai giu gio cu),
     * khong doi trang thai mon nen khong cham may trang thai BR4-6.
     */
    public OrderItem markReceived(GuestPrincipal guest, String orderItemId) {
        OrderItem item = orderItemRepository.findById(orderItemId)
                .orElseThrow(() -> ApiException.notFound("NOT_FOUND", "Order item not found"));
        Order order = orderRepository.findById(item.getOrderId())
                .orElseThrow(() -> ApiException.notFound("NOT_FOUND", "Order not found"));
        if (!guest.sessionId().equals(order.getGuestSessionId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ALLOW_UPDATE", "Order is not in your table");
        }
        if (!OrderItemStatus.SERVED.equals(item.getStatus())) {
            throw ApiException.badRequest("ITEM_NOT_SERVED", "Mon '" + item.getNameSnapshot() + "' chua duoc mang ra.");
        }
        if (item.getReceivedAt() != null) return item;
        item.setReceivedAt(Instant.now());
        item.setUpdatedBy(guest.guestName());
        OrderItem saved = orderItemRepository.save(item);
        events.send(SocketEvents.ORDER_UPDATE, order, saved.getId(), saved.getStatus());
        return saved;
    }

    /** Ten nguoi dat/sua phai la khach dang ngoi trong phien; moi ten chi kiem tra 1 lan. */
    private String requireGuestName(String sessionId, String name, Set<String> checked) {
        String trimmed = name.trim();
        if (checked.add(trimmed) && !guestRepository.existsBySessionIdAndName(sessionId, trimmed)) {
            throw ApiException.badRequest("NOT_FOUND", "Customer not found");
        }
        return trimmed;
    }

    // Lay phien ban dang mo cua khach
    private GuestSession currentSession(GuestPrincipal guest) {
        return sessionRepository.findById(guest.sessionId())
                .filter(GuestSession::open)
                .orElseThrow(() -> ApiException.notFound("TABLE_NOT_FOUND", CustomerService.INVALID_TABLE_MESSAGE));
    }

    // Chan sua don khi ban da thanh toan
    private void requireUnpaidSession(GuestPrincipal guest) {
        if (payments.existsBySessionIdAndPaymentSuccessTrue(guest.sessionId())) {
            throw ApiException.badRequest("NOT_ALLOW_UPDATE", "Order has been paid");
        }
    }

    // Chi sua duoc don cua ban minh (khac ban -> 404)
    private static void requireOwnSession(GuestPrincipal guest, Order order) {
        if (!guest.sessionId().equals(order.getGuestSessionId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ALLOW_UPDATE", "Order is not in your table");
        }
        if (Boolean.TRUE.equals(order.getIsPaid())) {
            throw ApiException.badRequest("NOT_ALLOW_UPDATE", "Order has been paid");
        }
    }
}
