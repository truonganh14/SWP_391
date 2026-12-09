package com.dineaura.repository;

import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByRestaurantIdAndRole(String restaurantId, Role role);

    long countByBranchIdAndRole(String branchId, Role role);

    long countByBranchId(String branchId);

    List<User> findByRestaurantIdAndRole(String restaurantId, Role role);
}
