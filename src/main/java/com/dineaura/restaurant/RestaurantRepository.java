package com.dineaura.restaurant;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface RestaurantRepository extends MongoRepository<Restaurant, String> {
    boolean existsByOwnerId(String ownerId);

    // Fetch only one candidate for onboarding. The unique index verifies the persisted invariant.
    Optional<Restaurant> findFirstByOwnerId(String ownerId);

    boolean existsBySlug(String slug);
}
