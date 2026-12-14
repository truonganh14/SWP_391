package com.dineaura.admin;

import com.dineaura.common.ApiResponse;
import com.dineaura.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 - API admin: dashboard, nha hang, tai khoan. (Goi dich vu: plan/AdminPlanController.) */
@Tag(name = "Admin")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {
    private final AdminDashboardService dashboard;
    private final AdminRestaurantService restaurants;
    private final AdminUserService users;

    public record StatusRequest(@NotBlank String status) {
    }

    public record ActivatePlanRequest(@NotBlank String planId, @NotNull @Min(1) @Max(36) Integer numberOfMonths) {
    }

    @Operation(summary = "So lieu tong")
    @GetMapping("/dashboard")
    public ResponseEntity<Map<String, Object>> dashboard() {
        return ApiResponse.ok(dashboard.summary());
    }

    // ---------- Nha hang ----------

    @Operation(summary = "Danh sach nha hang", description = "status: active|inactive. planState: active|expired|none.")
    @GetMapping("/restaurants")
    public ResponseEntity<Map<String, Object>> restaurants(@RequestParam(required = false) String q,
                                                           @RequestParam(required = false) String status,
                                                           @RequestParam(required = false) String planState,
                                                           @RequestParam(required = false) Integer page,
                                                           @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(restaurants.list(q, status, planState, page, limit));
    }

    @Operation(summary = "Chi tiet nha hang")
    @GetMapping("/restaurants/{id}")
    public ResponseEntity<Map<String, Object>> restaurant(@PathVariable String id) {
        return ApiResponse.ok(restaurants.detail(id));
    }

    @Operation(summary = "Khoa / mo nha hang", description = "status: active (mo) hoac inactive (khoa).")
    @PatchMapping("/restaurants/{id}/status")
    public ResponseEntity<Map<String, Object>> restaurantStatus(@PathVariable String id,
                                                                @Valid @RequestBody StatusRequest req) {
        return ApiResponse.ok(restaurants.setStatus(id, req.status()), "Da cap nhat trang thai nha hang.");
    }

    @Operation(summary = "Kich hoat / gia han goi cho nha hang (thu cong)")
    @PostMapping("/restaurants/{id}/plan")
    public ResponseEntity<Map<String, Object>> activatePlan(@AuthenticationPrincipal AuthUser me,
                                                            @PathVariable String id,
                                                            @Valid @RequestBody ActivatePlanRequest req) {
        return ApiResponse.ok(restaurants.activatePlan(id, req.planId(), req.numberOfMonths(), me.id()),
                "Da kich hoat goi dich vu.");
    }

    // ---------- Tai khoan ----------

    @Operation(summary = "Danh sach tai khoan", description = "role: ADMIN|OWNER|MANAGER|STAFF|KDS. status: active|inactive|banned.")
    @GetMapping("/users")
    public ResponseEntity<Map<String, Object>> users(@RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String role,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(users.list(q, role, status, page, limit));
    }

    @Operation(summary = "Chi tiet tai khoan")
    @GetMapping("/users/{id}")
    public ResponseEntity<Map<String, Object>> user(@PathVariable String id) {
        return ApiResponse.ok(users.detail(id));
    }

    @Operation(summary = "Khoa / mo tai khoan", description = "status: active hoac banned.")
    @PatchMapping("/users/{id}/status")
    public ResponseEntity<Map<String, Object>> userStatus(@PathVariable String id,
                                                          @Valid @RequestBody StatusRequest req) {
        return ApiResponse.ok(users.setStatus(id, req.status()), "Da cap nhat trang thai tai khoan.");
    }

    @Operation(summary = "Mo khoa tam (do nhap sai mat khau)")
    @PostMapping("/users/{id}/unlock")
    public ResponseEntity<Map<String, Object>> unlock(@PathVariable String id) {
        return ApiResponse.ok(users.unlock(id), "Da mo khoa tai khoan.");
    }
}
