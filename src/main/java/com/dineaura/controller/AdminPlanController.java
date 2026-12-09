package com.dineaura.controller;

import com.dineaura.dto.request.ActiveRequest;
import com.dineaura.dto.request.PlanRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.service.PlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 buoc 1: Super Admin tao / cap nhat goi dich vu. (/api/admin/** da gioi han role ADMIN trong SecurityConfig.) */
@Tag(name = "Admin - Plan")
@RestController
@RequestMapping("/api/admin/plans")
@RequiredArgsConstructor
public class AdminPlanController {
    private final PlanService planService;

    @Operation(summary = "List all plans (including inactive)")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list() {
        return ApiResponse.ok(planService.listAll());
    }

    @Operation(summary = "Get a plan")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable String id) {
        return ApiResponse.ok(planService.getById(id));
    }

    @Operation(summary = "Create a plan")
    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody PlanRequest req) {
        return ApiResponse.created(planService.create(req));
    }

    @Operation(summary = "Update a plan")
    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String id,
                                                      @Valid @RequestBody PlanRequest req) {
        return ApiResponse.ok(planService.update(id, req), "Cap nhat goi thanh cong.");
    }

    @Operation(summary = "Open or close a plan for registration")
    @PatchMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> setStatus(@PathVariable String id,
                                                         @Valid @RequestBody ActiveRequest req) {
        return ApiResponse.ok(planService.setActive(id, req.isActive()), "Cap nhat trang thai goi thanh cong.");
    }

    @Operation(summary = "Delete a plan (soft delete)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
        planService.delete(id);
        return ApiResponse.message("Da xoa goi.");
    }
}
