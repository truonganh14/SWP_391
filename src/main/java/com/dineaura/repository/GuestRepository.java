package com.dineaura.repository;

import com.dineaura.model.Guest;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface GuestRepository extends MongoRepository<Guest, String> {
    boolean existsBySessionIdAndName(String sessionId, String name);
}
