package com.dineaura.repository;

import com.dineaura.model.RefreshSession;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface RefreshSessionRepository extends MongoRepository<RefreshSession, String> {
    Optional<RefreshSession> findByJti(String jti);
}
