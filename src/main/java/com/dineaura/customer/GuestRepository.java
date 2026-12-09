package com.dineaura.customer;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface GuestRepository extends MongoRepository<Guest, String> {
    boolean existsBySessionIdAndName(String sessionId, String name);
}
