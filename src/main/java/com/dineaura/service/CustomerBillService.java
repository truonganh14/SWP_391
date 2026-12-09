package com.dineaura.service;

import com.dineaura.exception.ApiException;
import com.dineaura.model.GuestSession;
import com.dineaura.model.Order;
import com.dineaura.model.OrderItem;
import com.dineaura.model.OrderItemStatus;
import com.dineaura.model.Table;
import com.dineaura.repository.GuestSessionRepository;
import com.dineaura.repository.OrderItemRepository;
import com.dineaura.repository.OrderRepository;
import com.dineaura.repository.TableRepository;
import com.dineaura.security.GuestPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * UC-C03 View Bill: hoa don tam tinh cua phien ngoi ban hien tai (cac don chua thanh toan).
 * Tach mon da xac nhan (confirmed tro di) va mon dang cho duyet (pending); bo mon da huy.
 * WF5 dung lai du lieu nay de thanh toan / in hoa don.
 */
@Service
@RequiredArgsConstructor
public class CustomerBillService {
    private final GuestSessionRepository sessionRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final TableRepository tableRepository;

    public Map<String, Object> currentBill(GuestPrincipal guest) {
        GuestSession session = sessionRepository.findById(guest.sessionId())
                .filter(GuestSession::open)
                .orElseThrow(CustomerBillService::noBill);
        List<Order> orders = orderRepository.findByGuestSessionIdAndIsPaidFalse(session.getId());
        if (orders.isEmpty()) {
            throw noBill();
        }
        Map<String, Order> orderById = new LinkedHashMap<>();
        orders.forEach(o -> orderById.put(o.getId(), o));
        List<OrderItem> items = orderItemRepository.findByOrderIdIn(orderById.keySet()).stream()
                .filter(i -> !OrderItemStatus.CANCELLED.equals(i.getStatus()))
                .sorted(Comparator.comparing(OrderItem::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        if (items.isEmpty()) {
            throw noBill();
        }

        List<Map<String, Object>> confirmed = new ArrayList<>();
        List<Map<String, Object>> pending = new ArrayList<>();
        double subtotal = 0;
        double tax = 0;
        for (OrderItem i : items) {
            subtotal += i.lineSubtotal();
            tax += i.lineTax();
            (OrderItemStatus.PENDING.equals(i.getStatus()) ? pending : confirmed).add(line(i));
        }

        Table table = tableRepository.findById(session.getTableId()).orElse(null);
        Map<String, Object> tableInfo = new LinkedHashMap<>();
        tableInfo.put("_id", session.getTableId());
        tableInfo.put("name", table == null ? null : table.getName());

        Map<String, Object> bill = new LinkedHashMap<>();
        bill.put("sessionId", session.getId());
        bill.put("restaurantId", session.getRestaurantId());
        bill.put("branchId", session.getBranchId());
        bill.put("table", tableInfo);
        bill.put("orderIds", new ArrayList<>(orderById.keySet()));
        bill.put("confirmedItems", confirmed);
        bill.put("pendingItems", pending);
        bill.put("totalQuantity", items.stream().mapToInt(i -> i.getQuantity() == null ? 0 : i.getQuantity()).sum());
        bill.put("subtotal", subtotal);
        bill.put("taxAmount", tax);
        bill.put("total", subtotal + tax);
        bill.put("startedAt", session.getCreatedAt());
        return bill;
    }

    private static Map<String, Object> line(OrderItem i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orderItemId", i.getId());
        m.put("orderId", i.getOrderId());
        m.put("menuItemId", i.getMenuItemId());
        m.put("name", i.getNameSnapshot());
        m.put("price", i.getPriceSnapshot());
        m.put("quantity", i.getQuantity());
        m.put("taxRate", i.getTaxRateSnapshot());
        m.put("lineSubtotal", i.lineSubtotal());
        m.put("lineTax", i.lineTax());
        m.put("lineTotal", i.lineSubtotal() + i.lineTax());
        m.put("status", i.getStatus());
        m.put("note", i.getNote());
        m.put("createdBy", i.getCreatedBy());
        return m;
    }

    private static ApiException noBill() {
        return ApiException.notFound("NO_ACTIVE_BILL", "No active bill found.");
    }
}
