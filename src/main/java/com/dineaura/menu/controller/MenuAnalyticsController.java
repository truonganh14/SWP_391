package com.dineaura.menu.controller;

import com.dineaura.common.ApiResponse;
import com.dineaura.menu.service.MenuAnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * WF3-14 (BR-27): Top-selling menu items analytics endpoints for branch reporting (WF5).
 */
@Tag(name = "WF3 Menu Analytics")
@RestController
@RequiredArgsConstructor
public class MenuAnalyticsController {
    private final MenuAnalyticsService menuAnalyticsService;

    @Operation(summary = "Top selling menu items for a branch (BR-27)")
    @GetMapping("/api/branches/{branchId}/menu/top-items")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ResponseEntity<Map<String, Object>> topByBranch(@PathVariable String branchId,
                                                           @RequestParam(required = false) String from,
                                                           @RequestParam(required = false) String to,
                                                           @RequestParam(required = false) String period,
                                                           @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(menuAnalyticsService.topSellingByBranch(branchId, from, to, period, limit));
    }

    @Operation(summary = "Top selling menu items by restaurant or optional branch filter (BR-27)")
    @GetMapping("/api/menu/top-items")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ResponseEntity<Map<String, Object>> topByScope(@RequestParam(required = false) String branchId,
                                                          @RequestParam(required = false) String from,
                                                          @RequestParam(required = false) String to,
                                                          @RequestParam(required = false) String period,
                                                          @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(menuAnalyticsService.topSellingByScope(branchId, from, to, period, limit));
    }
}
