package com.dineaura.menu.service.impl;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.menu.dto.TopMenuItemResponse;
import com.dineaura.menu.dto.TopMenuItemsReportResponse;
import com.dineaura.menu.repository.MenuAnalyticsRepository;
import com.dineaura.menu.service.MenuAnalyticsService;
import com.dineaura.menu.service.MenuBusinessDay;
import com.dineaura.order.OrderItem;
import com.dineaura.order.OrderItemRepository;
import com.dineaura.order.OrderItemStatus;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * WF3-14 (BR-27): Computes top-selling dishes from paid orders (excluding cancelled items).
 */
@Service
@RequiredArgsConstructor
public class MenuAnalyticsServiceImpl implements MenuAnalyticsService {
    private final TenantService tenantService;
    private final RestaurantRepository restaurantRepository;
    private final MenuAnalyticsRepository menuAnalyticsRepository;
    private final OrderItemRepository orderItemRepository;

    private record DateRange(Instant start, Instant end, LocalDate fromDate, LocalDate toDate) {
    }

    @Override
    public TopMenuItemsReportResponse topSellingByBranch(String branchId, String from, String to, String period, int limit) {
        Branch branch = tenantService.requireBranch(Ids.require(branchId, "branchId"));
        return compute(branch.getRestaurantId(), branch.getId(), from, to, period, limit);
    }

    @Override
    public TopMenuItemsReportResponse topSellingByScope(String requestedBranchId, String from, String to, String period, int limit) {
        String restaurantId = tenantService.getCurrentRestaurantId();
        String scopedBranchId = null;
        if (!Ids.blank(requestedBranchId)) {
            Branch branch = tenantService.requireBranch(Ids.require(requestedBranchId, "branchId"));
            scopedBranchId = branch.getId();
        } else if (tenantService.getCurrentRole() != Role.OWNER) {
            scopedBranchId = tenantService.getAccessibleBranchIds().stream().findFirst()
                    .orElseThrow(() -> ApiException.forbidden("Tai khoan chua duoc gan chi nhanh."));
        }
        return compute(restaurantId, scopedBranchId, from, to, period, limit);
    }

    private TopMenuItemsReportResponse compute(String restaurantId, String branchId,
                                               String from, String to, String period, int limit) {
        ZoneId zone = resolveZone(restaurantId);
        DateRange range = resolveRange(from, to, period, zone);
        int safeLimit = limit < 1 ? 10 : Math.min(limit, 100);

        List<String> paidOrderIds = menuAnalyticsRepository.findPaidOrderIdsInRange(
                restaurantId, branchId, range.start(), range.end());
        List<OrderItem> items = paidOrderIds.isEmpty() ? List.of()
                : orderItemRepository.findByOrderIdIn(paidOrderIds);

        Map<String, TopItemAcc> grouped = new LinkedHashMap<>();
        for (OrderItem item : items) {
            if (OrderItemStatus.CANCELLED.equalsIgnoreCase(item.getStatus())) {
                continue;
            }
            String key = item.getMenuItemId() != null ? item.getMenuItemId() : item.getNameSnapshot();
            TopItemAcc acc = grouped.computeIfAbsent(key,
                    k -> new TopItemAcc(item.getMenuItemId(), item.getNameSnapshot()));
            int qty = item.getQuantity() == null ? 0 : item.getQuantity();
            acc.totalQuantity += qty;
            acc.totalRevenue += item.lineSubtotal() + item.lineTax();
        }

        List<TopMenuItemResponse> topList = grouped.values().stream()
                .sorted(Comparator.comparingLong((TopItemAcc a) -> a.totalQuantity).reversed())
                .limit(safeLimit)
                .map(a -> {
                    long rounded = Math.round(a.totalRevenue);
                    return new TopMenuItemResponse(
                            a.menuItemId,
                            a.menuItemId,
                            a.name,
                            a.totalQuantity,
                            a.totalQuantity,
                            rounded,
                            rounded
                    );
                })
                .toList();

        return new TopMenuItemsReportResponse(
                branchId != null ? "branch" : "restaurant",
                branchId,
                zone.getId(),
                range.fromDate().toString(),
                range.toDate().toString(),
                topList
        );
    }

    private ZoneId resolveZone(String restaurantId) {
        Restaurant restaurant = restaurantRepository.findById(restaurantId).orElse(null);
        String tz = restaurant != null && restaurant.getSettings() != null
                ? restaurant.getSettings().getTimezone()
                : null;
        if (tz == null || tz.isBlank()) return MenuBusinessDay.DEFAULT_ZONE;
        try {
            return ZoneId.of(tz.trim());
        } catch (DateTimeException e) {
            return MenuBusinessDay.DEFAULT_ZONE;
        }
    }

    private static DateRange resolveRange(String from, String to, String period, ZoneId zone) {
        LocalDate today = LocalDate.now(zone);
        if (from != null && !from.isBlank()) {
            LocalDate fromDate;
            LocalDate toDate;
            try {
                fromDate = LocalDate.parse(from.trim());
                toDate = (to != null && !to.isBlank()) ? LocalDate.parse(to.trim()) : today;
            } catch (DateTimeParseException e) {
                throw ApiException.badRequest("INVALID_FIELDS", "Dinh dang ngay khong hop le (YYYY-MM-DD).");
            }
            if (toDate.isBefore(fromDate)) {
                throw ApiException.badRequest("INVALID_FIELDS", "Ngay ket thuc khong duoc nho hon ngay bat dau.");
            }
            return new DateRange(fromDate.atStartOfDay(zone).toInstant(),
                    toDate.plusDays(1).atStartOfDay(zone).toInstant(), fromDate, toDate);
        }

        String p = period == null ? "7d" : period.trim().toLowerCase();
        LocalDate fromDate = switch (p) {
            case "30d" -> today.minusDays(29);
            case "90d" -> today.minusDays(89);
            case "mtd" -> today.withDayOfMonth(1);
            default -> today.minusDays(6);
        };
        return new DateRange(fromDate.atStartOfDay(zone).toInstant(),
                today.plusDays(1).atStartOfDay(zone).toInstant(), fromDate, today);
    }

    private static class TopItemAcc {
        final String menuItemId;
        final String name;
        long totalQuantity;
        double totalRevenue;

        TopItemAcc(String menuItemId, String name) {
            this.menuItemId = menuItemId;
            this.name = name;
        }
    }
}
