package com.dineaura.menu.repository;

import java.time.Instant;
import java.util.Map;

/**
 * Aggregates non-cancelled ordered serving counts per menu item for a branch across day/week/month windows.
 */
public interface MenuQuotaRepository {
    record SoldCounts(int day, int week, int month) {
        public static final SoldCounts ZERO = new SoldCounts(0, 0, 0);
    }

    Map<String, SoldCounts> soldCountsForBranch(String branchId,
                                                Instant dayStart,
                                                Instant weekStart,
                                                Instant monthStart,
                                                Instant rangeEnd);
}
