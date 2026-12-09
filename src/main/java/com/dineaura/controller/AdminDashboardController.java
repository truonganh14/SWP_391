package com.dineaura.controller;

import com.dineaura.dto.response.ApiResponse;
import com.dineaura.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Dashboard Super Admin (muc 16). /api/admin/** da gioi han role ADMIN. */
@Tag(name = "Admin - Dashboard")
@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {
    private final DashboardService dashboardService;

    @Operation(summary = "Platform overview: restaurants, accounts, plans, subscriptions, revenue, pending requests")
    @GetMapping
    public ResponseEntity<Map<String, Object>> overview() {
        return ApiResponse.ok(dashboardService.overview());
    }
}
