package com.dineaura.menu.service;

import com.dineaura.menu.dto.TopMenuItemsReportResponse;

/**
 * WF3-14 (BR-27): Branch & chain top-selling menu items analytics API for WF5 reporting integration.
 */
public interface MenuAnalyticsService {
    TopMenuItemsReportResponse topSellingByBranch(String branchId, String from, String to, String period, int limit);

    TopMenuItemsReportResponse topSellingByScope(String branchId, String from, String to, String period, int limit);
}
