package com.dineaura.repository;

import com.dineaura.model.PlanRegistration;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface PlanRegistrationRepository extends MongoRepository<PlanRegistration, String> {
    boolean existsByRestaurantIdAndStatus(String restaurantId, String status);

    Optional<PlanRegistration> findByIdAndOwnerId(String id, String ownerId);
}
