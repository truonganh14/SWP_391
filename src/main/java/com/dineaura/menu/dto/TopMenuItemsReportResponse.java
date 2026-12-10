package com.dineaura.menu.dto;

import java.util.List;

public record TopMenuItemsReportResponse(
        String scope,
        String branchId,
        String timeZone,
        String from,
        String to,
        List<TopMenuItemResponse> items
) {
}
