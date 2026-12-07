package com.dineaura.repository;

import com.dineaura.model.DefaultMenuItem;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface DefaultMenuItemRepository extends MongoRepository<DefaultMenuItem, String> {
    /** isDeleted "not true" de lay ca mon cu chua co field isDeleted. */
    List<DefaultMenuItem> findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(String restaurantId, Boolean isDeleted);
}
