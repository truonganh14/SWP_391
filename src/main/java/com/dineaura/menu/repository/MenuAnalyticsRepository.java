package com.dineaura.menu.repository;

import java.time.Instant;
import java.util.List;

/**
 * Encapsulates dynamic MongoTemplate queries needed for WF3 top-selling menu analytics (BR-27).
 */
public interface MenuAnalyticsRepository {
    List<String> findPaidOrderIdsInRange(String restaurantId, String branchId, Instant start, Instant end);
}
