package com.dineaura.menu.repository;

import com.dineaura.order.Order;
import com.dineaura.order.OrderItem;
import com.dineaura.order.OrderItemStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.data.mongodb.core.query.Criteria.where;

@Repository
@RequiredArgsConstructor
public class MenuQuotaRepositoryImpl implements MenuQuotaRepository {
    private final MongoTemplate mongo;

    @Override
    public Map<String, SoldCounts> soldCountsForBranch(String branchId,
                                                       Instant dayStart,
                                                       Instant weekStart,
                                                       Instant monthStart,
                                                       Instant rangeEnd) {
        Instant earliest = dayStart;
        if (weekStart.isBefore(earliest)) earliest = weekStart;
        if (monthStart.isBefore(earliest)) earliest = monthStart;

        Query orderQuery = Query.query(where("branchId").is(branchId)
                .and("createdAt").gte(earliest).lt(rangeEnd));
        orderQuery.fields().include("createdAt");
        List<Order> orders = mongo.find(orderQuery, Order.class);
        if (orders.isEmpty()) {
            return Map.of();
        }

        Map<String, Instant> orderTimes = new HashMap<>(orders.size());
        for (Order order : orders) {
            if (order.getId() != null && order.getCreatedAt() != null) {
                orderTimes.put(order.getId(), order.getCreatedAt());
            }
        }
        if (orderTimes.isEmpty()) {
            return Map.of();
        }

        Query itemQuery = Query.query(where("orderId").in(orderTimes.keySet())
                .and("status").ne(OrderItemStatus.CANCELLED));
        itemQuery.fields().include("orderId", "menuItemId", "quantity");

        Map<String, int[]> totals = new HashMap<>();
        for (OrderItem item : mongo.find(itemQuery, OrderItem.class)) {
            if (item.getMenuItemId() == null || item.getQuantity() == null || item.getQuantity() <= 0) {
                continue;
            }
            Instant createdAt = orderTimes.get(item.getOrderId());
            if (createdAt == null) {
                continue;
            }
            int qty = item.getQuantity();
            int[] counts = totals.computeIfAbsent(item.getMenuItemId(), k -> new int[3]);
            if (!createdAt.isBefore(dayStart)) counts[0] += qty;
            if (!createdAt.isBefore(weekStart)) counts[1] += qty;
            if (!createdAt.isBefore(monthStart)) counts[2] += qty;
        }

        Map<String, SoldCounts> result = new HashMap<>(totals.size());
        totals.forEach((menuItemId, c) -> result.put(menuItemId, new SoldCounts(c[0], c[1], c[2])));
        return result;
    }
}
