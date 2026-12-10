package com.dineaura.menu.repository;

import com.dineaura.menu.DefaultMenuItem;

import java.util.List;

/**
 * Custom repository port encapsulating dynamic MongoTemplate queries for DefaultMenuItem (SRP/DIP).
 */
public interface DefaultMenuItemRepositoryCustom {
    List<DefaultMenuItem> findNotDeletedByRestaurant(String restaurantId);
}
