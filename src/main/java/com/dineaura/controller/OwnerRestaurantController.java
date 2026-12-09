package com.dineaura.controller;

import com.dineaura.dto.request.RestaurantPayload;
import com.dineaura.dto.request.RestaurantRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.security.AuthUser;
import com.dineaura.service.RestaurantService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * WF1 buoc 2: Owner tao va quan ly nha hang cua minh.
 * Nhan ca duong dan cu cua backend Express (/api/restaurants, /api/restaurants/owned) de frontend hien tai
 * chay khong phai sua, va duong dan moi /api/owner/restaurant.
 */
@Tag(name = "Owner - Restaurant")
@RestController
@RequestMapping({"/api/restaurants", "/api/owner/restaurant"})
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
public class OwnerRestaurantController {
    private final RestaurantService restaurantService;

    @Operation(summary = "Create my restaurant (it can operate once a plan is activated)")
    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@AuthenticationPrincipal AuthUser me,
                                                      @Valid @RequestBody RestaurantRequest req) {
        return ApiResponse.created(restaurantService.create(me, req));
    }

    @Operation(summary = "Get my restaurant with branch count and current subscription")
    @GetMapping({"", "/owned"})
    public ResponseEntity<Map<String, Object>> get(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(restaurantService.getMine(me));
    }

    @Operation(summary = "Update my restaurant (partial: name, logoLink, settings{taxRate,currency,timezone}, defaultBankAccount)")
    @PutMapping
    public ResponseEntity<Map<String, Object>> update(@AuthenticationPrincipal AuthUser me,
                                                      @RequestBody JsonNode body) {
        return ApiResponse.ok(restaurantService.updateMine(me, RestaurantPayload.from(body)),
                "Cap nhat nha hang thanh cong.");
    }
}
