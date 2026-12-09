package com.dineaura.repository;

import com.dineaura.model.OrderItem;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface OrderItemRepository extends MongoRepository<OrderItem, String> {
    List<OrderItem> findByOrderId(String orderId);

    List<OrderItem> findByOrderIdIn(Collection<String> orderIds);

    long countByOrderId(String orderId);
}
