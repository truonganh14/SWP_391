package com.dineaura.controller;

import com.dineaura.dto.response.ApiResponse;
import com.dineaura.service.PlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Owner xem cac goi dang mo ban (can dang nhap). Quan tri goi nam o AdminPlanController. */
@Tag(name = "Plan")
@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
public class PlanController {
    private final PlanService planService;

    @Operation(summary = "List plans open for registration")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list() {
        return ApiResponse.ok(planService.listAvailable());
    }

    @Operation(summary = "Get one plan open for registration")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable String id) {
        return ApiResponse.ok(planService.getAvailable(id));
    }
}
