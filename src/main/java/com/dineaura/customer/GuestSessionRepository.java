package com.dineaura.customer;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/** Doc / ghi collection `guestsessions`: phien ban dang mo (endedAt = null) hoac da dong. */
public interface GuestSessionRepository extends MongoRepository<GuestSession, String> {
    Optional<GuestSession> findFirstByRestaurantIdAndBranchIdAndTableIdAndEndedAtIsNull(
            String restaurantId, String branchId, String tableId);

    Optional<GuestSession> findFirstByTableIdAndEndedAtIsNullOrderByCreatedAtDesc(String tableId);

    List<GuestSession> findByTableIdAndEndedAtIsNull(String tableId);

    List<GuestSession> findByBranchIdAndEndedAtIsNull(String branchId);
}
