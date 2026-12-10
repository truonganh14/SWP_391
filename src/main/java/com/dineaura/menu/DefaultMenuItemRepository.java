package com.dineaura.menu;

import com.dineaura.menu.repository.DefaultMenuItemRepositoryCustom;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DefaultMenuItemRepository
        extends MongoRepository<DefaultMenuItem, String>, DefaultMenuItemRepositoryCustom {
    /** isDeleted "not true" de lay ca mon cu chua co field isDeleted. */
    List<DefaultMenuItem> findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(String restaurantId, Boolean isDeleted);

    Optional<DefaultMenuItem> findByIdAndRestaurantIdAndIsDeletedNot(String id, String restaurantId, Boolean isDeleted);

    List<DefaultMenuItem> findByIdInAndRestaurantIdAndIsDeletedNot(Collection<String> ids, String restaurantId, Boolean isDeleted);

    long countByCategoryIdAndRestaurantIdAndIsDeletedNot(String categoryId, String restaurantId, Boolean isDeleted);

    List<DefaultMenuItem> findByRestaurantIdAndCategoryIdInAndIsDeletedNot(
            String restaurantId, Collection<String> categoryIds, Boolean isDeleted);

    boolean existsByRestaurantIdAndNameIgnoreCaseAndIsDeletedNot(
            String restaurantId, String name, Boolean isDeleted);
}
