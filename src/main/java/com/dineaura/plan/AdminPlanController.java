package com.dineaura.plan;

import com.dineaura.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 - Admin quan ly goi dich vu. */
@Tag(name = "Admin - Goi dich vu")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/admin/plans")
@RequiredArgsConstructor
public class AdminPlanController {
    private final PlanService plans;

    @Operation(summary = "Danh sach goi")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list() {
        return ApiResponse.ok(plans.list());
    }

    @Operation(summary = "Danh sach quyen tinh nang co the gan cho goi")
    @GetMapping("/rights")
    public ResponseEntity<Map<String, Object>> rights() {
        return ApiResponse.ok(Plan.RIGHTS);
    }

    @Operation(summary = "Chi tiet goi")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable String id) {
        return ApiResponse.ok(plans.get(id));
    }

    @Operation(summary = "Tao goi")
    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody PlanRequest req) {
        return ApiResponse.of(HttpStatus.CREATED, "Da tao goi dich vu.", plans.create(req));
    }

    @Operation(summary = "Sua goi")
    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String id, @Valid @RequestBody PlanRequest req) {
        return ApiResponse.ok(plans.update(id, req), "Da cap nhat goi dich vu.");
    }

    @Operation(summary = "Xoa goi (chi khi chua nha hang nao dung)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
        plans.delete(id);
        return ApiResponse.message("Da xoa goi dich vu.");
    }
}
