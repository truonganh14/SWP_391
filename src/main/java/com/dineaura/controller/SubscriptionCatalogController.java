package com.dineaura.controller;

import com.dineaura.dto.response.ApiResponse;
import com.dineaura.exception.ApiException;
import com.dineaura.security.AuthUser;
import com.dineaura.service.PlanCatalogService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Goi dich vu theo hop dong cua frontend chinh (giong backend Express cu): xem bang gia theo so thang va mua goi.
 * Mua goi = gui yeu cau dang ky cho Super Admin duyet (xem {@link PlanCatalogService}).
 */
@Tag(name = "Subscriptions (plan catalog)")
@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
public class SubscriptionCatalogController {
    private final PlanCatalogService catalogService;

    @Operation(summary = "Plans open for sale, with price tiers per number of months")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list() {
        return ApiResponse.ok(catalogService.list());
    }

    @Operation(summary = "One plan open for sale")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable String id) {
        return ApiResponse.ok(catalogService.get(id));
    }

    @Operation(summary = "Buy a plan for N months (Owner). Body: { id, numberOfMonths }. Creates a registration for Super Admin approval")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/buy")
    public ResponseEntity<Map<String, Object>> buy(@AuthenticationPrincipal AuthUser me, @RequestBody JsonNode body) {
        String planId = text(body, "id");
        if (planId == null) planId = text(body, "planId");
        if (planId == null) {
            throw ApiException.badRequest("INVALID_FIELDS", "Can co id cua goi dich vu.");
        }
        int months = 1;
        JsonNode monthsNode = body == null ? null : body.get("numberOfMonths");
        if (monthsNode != null && !monthsNode.isNull()) {
            if (!monthsNode.canConvertToInt()) {
                throw ApiException.badRequest("INVALID_FIELDS", "numberOfMonths phai la so nguyen.");
            }
            months = monthsNode.asInt();
        }
        return ApiResponse.ok(catalogService.buy(me, planId, months),
                "Da gui yeu cau dang ky goi. Goi se co hieu luc sau khi quan tri vien xac nhan thanh toan.");
    }

    private static String text(JsonNode body, String field) {
        JsonNode v = body == null ? null : body.get(field);
        if (v == null || v.isNull() || v.isContainerNode() || v.asText().isBlank()) return null;
        return v.asText().trim();
    }
}
