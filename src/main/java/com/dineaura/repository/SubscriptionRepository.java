package com.dineaura.repository;

import com.dineaura.model.Subscription;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends MongoRepository<Subscription, String> {
    List<Subscription> findByRestaurantIdAndStatus(String restaurantId, String status);

    Optional<Subscription> findFirstByRestaurantIdAndStatusAndEndDateAfterOrderByEndDateDesc(
            String restaurantId, String status, Instant now);

    List<Subscription> findByRestaurantIdOrderByStartDateDesc(String restaurantId);

    boolean existsByRestaurantId(String restaurantId);
}
