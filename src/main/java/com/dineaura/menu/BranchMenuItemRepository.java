package com.dineaura.menu;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface BranchMenuItemRepository extends MongoRepository<BranchMenuItem, String> {
    List<BranchMenuItem> findByBranchId(String branchId);

    Optional<BranchMenuItem> findByRestaurantIdAndBranchIdAndDefaultMenuItemId(
            String restaurantId, String branchId, String defaultMenuItemId);
}
