package com.dineaura.menu;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends MongoRepository<Category, String> {
    List<Category> findByRestaurantIdOrderByCreatedAtAsc(String restaurantId);

    Optional<Category> findByIdAndRestaurantId(String id, String restaurantId);

    List<Category> findByIdInAndRestaurantId(Collection<String> ids, String restaurantId);

    boolean existsByRestaurantIdAndNameIgnoreCase(String restaurantId, String name);
}
