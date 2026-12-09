package com.dineaura.repository;

import com.dineaura.model.GuestSession;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface GuestSessionRepository extends MongoRepository<GuestSession, String> {
    Optional<GuestSession> findFirstByRestaurantIdAndBranchIdAndTableIdAndEndedAtIsNull(
            String restaurantId, String branchId, String tableId);

    Optional<GuestSession> findFirstByTableIdAndEndedAtIsNullOrderByCreatedAtDesc(String tableId);
}
