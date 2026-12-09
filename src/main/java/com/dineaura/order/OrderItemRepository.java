package com.dineaura.order;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public interface OrderItemRepository extends MongoRepository<OrderItem, String> {
    List<OrderItem> findByOrderId(String orderId);

    List<OrderItem> findByOrderIdIn(Collection<String> orderIds);

    /** Mon cua nhieu don trong 1 query, gom theo orderId (dung cho man nhan vien, bep va khach). */
    default Map<String, List<OrderItem>> groupByOrder(Collection<Order> orders) {
        return findByOrderIdIn(orders.stream().map(Order::getId).toList()).stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId));
    }
}
