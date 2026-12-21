package com.dineaura.customer;

import org.springframework.data.mongodb.repository.MongoRepository;

/** Doc / ghi collection `guests`: ten tung khach trong phien ban (khong cho trung ten trong cung phien). */
public interface GuestRepository extends MongoRepository<Guest, String> {
    boolean existsBySessionIdAndName(String sessionId, String name);
}
