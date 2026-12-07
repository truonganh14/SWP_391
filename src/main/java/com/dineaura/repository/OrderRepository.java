package com.dineaura.repository;

import com.dineaura.model.Order;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface OrderRepository extends MongoRepository<Order, String> {
    List<Order> findByGuestSessionIdAndTableIdOrderByCreatedAtAsc(String guestSessionId, String tableId);

    List<Order> findByGuestSessionIdAndIsPaidFalse(String guestSessionId);
}
