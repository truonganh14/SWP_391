package com.dineaura.customer;

import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.customer.dto.CreateOrderRequest;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.customer.dto.UpdateOrderItemsRequest;
import com.dineaura.order.Order;
import com.dineaura.order.OrderItem;
import com.dineaura.order.OrderItemRepository;
import com.dineaura.order.OrderItemStatus;
import com.dineaura.order.OrderRepository;
import com.dineaura.payment.PaymentRepository;
import com.dineaura.table.Table;
import com.dineaura.table.TableRepository;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.tasknotif.TaskNotifService;
import com.dineaura.user.Role;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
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
    private final CustomerGuard guard;
    private final CustomerService customerService;
    private final CustomerMenuService menuService;
    private final GuestSessionRepository sessionRepository;
    private final GuestRepository guestRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final TableRepository tableRepository;
    private final TaskNotifService taskNotifService;
    private final RealtimeNotifier notifier;
    private final ObjectMapper objectMapper;
    private final SessionCartService cartService;
    private final PaymentRepository payments;

    public Order create(GuestPrincipal guest, String restaurantId, String branchId, CreateOrderRequest req) {
        return SessionMutationLock.within(guest.sessionId(), () -> {
            requireUnpaidSession(guest);
            return createOrder(guest, restaurantId, branchId, req);
        });
    }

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

        // Gia theo menu chi nhanh (ke ca mon an tren menu khach, nhu backend cu dung quyen MANAGER).
        Map<String, MenuItemView> menu = menuService
                .branchMenu(restaurantId, branchId, false, CustomerMenuService.Filter.NONE).stream()
                .collect(Collectors.toMap(MenuItemView::id, Function.identity()));
        Set<String> soldOut = menuService.soldOutToday(branchId);
        Set<String> checkedNames = new HashSet<>();

        List<OrderItem> items = new ArrayList<>();
        double subtotal = 0;
        double tax = 0;
        for (CreateOrderRequest.Item it : req.orderItems()) {
            MenuItemView m = menu.get(it.menuItemId());
            if (m == null) {
                throw ApiException.badRequest("MENU_ITEM_NOT_FOUND", "Menu item not found");
            }
            if (soldOut.contains(m.id())) {
                throw ApiException.badRequest("MENU_ITEM_SOLD_OUT", "Menu item " + m.name() + " is sold out");
            }
            String createdBy = it.createdBy().trim();
            if (checkedNames.add(createdBy) && !guestRepository.existsBySessionIdAndName(session.getId(), createdBy)) {
                throw ApiException.badRequest("NOT_FOUND", "Customer not found");
            }
            OrderItem oi = new OrderItem();
            oi.setMenuItemId(m.id());
            oi.setNameSnapshot(m.name());
            oi.setPriceSnapshot(m.price());
            oi.setTaxRateSnapshot(m.taxRate());
            oi.setQuantity(it.quantity());
            oi.setNote(it.note());
            oi.setCreatedBy(createdBy);
            oi.setIsSeed(guest.seeding() ? true : null);
            subtotal += oi.lineSubtotal();
            tax += oi.lineTax();
            items.add(oi);
        }

        table.setIsAvailable(false);
        tableRepository.save(table);

        Order order = new Order();
        order.setRestaurantId(restaurantId);
        order.setBranchId(branchId);
        order.setTableId(tableId);
        order.setGuestSessionId(session.getId());
        order.setNote(req.note());
        order.setSubtotal(subtotal);
        order.setTaxAmount(tax);
        order.setTotal(subtotal + tax);
        order.setIsSeed(guest.seeding() ? true : null);
        order = orderRepository.save(order);

        String orderId = order.getId();
        items.forEach(i -> i.setOrderId(orderId));
        orderItemRepository.saveAll(items);

        Map<String, Object> tableRef = new LinkedHashMap<>();
        tableRef.put("id", table.getId());
        tableRef.put("name", table.getName());
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("table", tableRef);
        event.put("orderItems", items);
        notifier.emit(SocketEvents.ORDER_CREATE, event,
                SocketRooms.branchRole(Role.STAFF, branchId),
                SocketRooms.restaurantRole(Role.OWNER, restaurantId),
                SocketRooms.session(session.getId()));
        // Tru cac mon vua dat khoi gio chung cua ban (cac may khac nhan cart:updated).
        cartService.removeOrdered(session.getId(), guest.guestName(), items.stream()
                .collect(Collectors.toMap(OrderItem::getMenuItemId, OrderItem::getQuantity, Integer::sum)));
        taskNotifService.add("New order", "Table " + table.getName() + " need confirm order!",
                restaurantId, branchId, guest.seeding());
        return order;
    }

    /** Cac don cua ban trong phien hien tai kem mon; null neu chua co don. */
    public Map<String, Object> ordersOfTable(GuestPrincipal guest, String tableId) {
        List<Order> orders = orderRepository
                .findByGuestSessionIdAndTableIdOrderByCreatedAtAsc(guest.sessionId(), tableId);
        if (orders.isEmpty()) {
            return null;
        }
        Map<String, List<OrderItem>> itemsByOrder = orderItemRepository
                .findByOrderIdIn(orders.stream().map(Order::getId).toList()).stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId));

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

    /** Khach chi duoc giam so luong / sua ghi chu cua mon chua nau. */
    public Order updateItems(GuestPrincipal guest, String orderId, UpdateOrderItemsRequest req) {
        return SessionMutationLock.within(guest.sessionId(), () -> {
            requireUnpaidSession(guest);
            return updateOrderItems(guest, orderId, req);
        });
    }

    private Order updateOrderItems(GuestPrincipal guest, String orderId, UpdateOrderItemsRequest req) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("NOT_FOUND", "Order not found"));
        requireOwnSession(guest, order);

        Map<String, OrderItem> current = orderItemRepository.findByOrderId(orderId).stream()
                .collect(Collectors.toMap(OrderItem::getId, Function.identity()));
        Set<String> checkedNames = new HashSet<>();
        List<OrderItem> changed = new ArrayList<>();
        // Kiem tra het truoc roi moi luu, de khong sua mot nua khi gap loi.
        for (UpdateOrderItemsRequest.Item it : req.orderItems()) {
            String updatedBy = it.updatedBy().trim();
            if (checkedNames.add(updatedBy) && !guestRepository.existsBySessionIdAndName(guest.sessionId(), updatedBy)) {
                throw ApiException.badRequest("NOT_FOUND", "Customer not found");
            }
            OrderItem oi = current.get(it.orderItemId());
            if (oi == null) {
                throw ApiException.notFound("NOT_FOUND", "Order item with ID " + it.orderItemId() + " not found");
            }
            if (!OrderItemStatus.editableByCustomer(oi.getStatus())) {
                throw ApiException.badRequest("NOT_ALLOW_UPDATE", "Order item " + oi.getId()
                        + " cannot be updated because its status is " + oi.getStatus());
            }
            if (it.quantity() != null && it.quantity() >= oi.getQuantity()) {
                throw ApiException.badRequest("INVALID_FIELDS", "Quantity for order item " + oi.getId()
                        + " can only be decreased (current: " + oi.getQuantity() + ", requested: " + it.quantity() + ")");
            }
            if (it.quantity() != null) oi.setQuantity(it.quantity());
            if (it.note() != null) oi.setNote(it.note());
            oi.setUpdatedBy(updatedBy);
            changed.add(oi);
        }
        orderItemRepository.saveAll(changed);
        recalculate(order, new ArrayList<>(current.values()));
        Order saved = orderRepository.save(order);

        Map<String, Object> event = new LinkedHashMap<>();
        event.put("tableId", order.getTableId());
        event.put("orderId", order.getId());
        event.put("orderItems", changed);
        notifier.emit(SocketEvents.ORDER_UPDATE, event, orderRooms(order));
        return saved;
    }

    public void deleteItem(GuestPrincipal guest, String orderItemId) {
        SessionMutationLock.within(guest.sessionId(), () -> {
            requireUnpaidSession(guest);
            deleteOrderItem(guest, orderItemId);
            return null;
        });
    }

    private void deleteOrderItem(GuestPrincipal guest, String orderItemId) {
        OrderItem oi = orderItemRepository.findById(orderItemId)
                .orElseThrow(() -> ApiException.notFound("ORDER_ITEM_NOT_FOUND", "Order item not found"));
        Order order = orderRepository.findById(oi.getOrderId())
                .orElseThrow(() -> ApiException.notFound("ORDER_ITEM_NOT_FOUND", "Order item not found"));
        if (!OrderItemStatus.editableByCustomer(oi.getStatus())) {
            throw ApiException.badRequest("NOT_ALLOW_UPDATE",
                    "Order item cannot be deleted because it is being prepared by staff");
        }
        if (!guest.sessionId().equals(order.getGuestSessionId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ALLOW_UPDATE",
                    "Order item cannot be deleted because it is not in your table");
        }
        orderItemRepository.delete(oi);
        List<OrderItem> remain = orderItemRepository.findByOrderId(order.getId());
        if (remain.isEmpty()) {
            orderRepository.delete(order);
        } else {
            recalculate(order, remain);
            orderRepository.save(order);
        }
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("orderItemId", orderItemId);
        event.put("orderId", order.getId());
        event.put("tableId", order.getTableId());
        notifier.emit(SocketEvents.ORDER_ITEM_DELETED, event, orderRooms(order));
    }

    /** Nhan vien + bep chi nhanh, chu nha hang va cac khach cung ban. */
    private static List<String> orderRooms(Order order) {
        return List.of(
                SocketRooms.branchRole(Role.STAFF, order.getBranchId()),
                SocketRooms.branchRole(Role.KDS, order.getBranchId()),
                SocketRooms.restaurantRole(Role.OWNER, order.getRestaurantId()),
                SocketRooms.session(order.getGuestSessionId()));
    }

    private GuestSession currentSession(GuestPrincipal guest) {
        return sessionRepository.findById(guest.sessionId())
                .filter(GuestSession::open)
                .orElseThrow(() -> ApiException.notFound("TABLE_NOT_FOUND", CustomerService.INVALID_TABLE_MESSAGE));
    }

    private void requireUnpaidSession(GuestPrincipal guest) {
        if (payments.existsBySessionIdAndPaymentSuccessTrue(guest.sessionId())) {
            throw ApiException.badRequest("NOT_ALLOW_UPDATE", "Order has been paid");
        }
    }

    private static void requireOwnSession(GuestPrincipal guest, Order order) {
        if (!guest.sessionId().equals(order.getGuestSessionId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ALLOW_UPDATE", "Order is not in your table");
        }
        if (Boolean.TRUE.equals(order.getIsPaid())) {
            throw ApiException.badRequest("NOT_ALLOW_UPDATE", "Order has been paid");
        }
    }

    /** Tinh lai tien don tu cac mon (bo mon da huy). */
    private static void recalculate(Order order, List<OrderItem> items) {
        double subtotal = 0;
        double tax = 0;
        for (OrderItem i : items) {
            if (OrderItemStatus.CANCELLED.equals(i.getStatus())) continue;
            subtotal += i.lineSubtotal();
            tax += i.lineTax();
        }
        order.setSubtotal(subtotal);
        order.setTaxAmount(tax);
        order.setTotal(subtotal + tax);
    }
}
