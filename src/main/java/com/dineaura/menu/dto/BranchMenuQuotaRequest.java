package com.dineaura.menu.dto;

/**
 * Quota limits for a menu item at a specific branch (null = unlimited).
 */
public record BranchMenuQuotaRequest(
        Integer dailyQuota,
        Integer weeklyQuota,
        Integer monthlyQuota
) {
}
