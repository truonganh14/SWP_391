package com.dineaura.controller;

import com.dineaura.dto.request.ActiveRequest;
import com.dineaura.dto.request.CreateStaffRequest;
import com.dineaura.dto.request.UpdateStaffRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.ratelimit.RateLimit;
import com.dineaura.security.AuthUser;
import com.dineaura.security.RequirePlan;
import com.dineaura.service.StaffAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Quan ly tai khoan manager / staff / bep (KDS) cua nha hang. Owner: ca nha hang; Manager: STAFF + KDS cua chi nhanh minh. */
@Tag(name = "Staff accounts")
@RestController
@RequestMapping("/api/staff-accounts")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@RequiredArgsConstructor
public class StaffAccountController {
    private final StaffAccountService staffService;

    @Operation(summary = "List staff accounts (filter by role, branchId, status, keyword)")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthUser me,
                                                    @RequestParam(required = false) String role,
                                                    @RequestParam(required = false) String branchId,
                                                    @RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(staffService.list(me, role, branchId, status, keyword, page, limit));
    }

    @Operation(summary = "Get one staff account")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return ApiResponse.ok(staffService.get(me, id));
    }

    @Operation(summary = "Create a MANAGER / STAFF / KDS account; a temporary password is emailed to the user")
    @RequirePlan
    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@AuthenticationPrincipal AuthUser me,
                                                      @Valid @RequestBody CreateStaffRequest req) {
        return ApiResponse.created(staffService.create(me, req));
    }

    @Operation(summary = "Update name / phone / role / branch of a staff account")
    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> update(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                      @Valid @RequestBody UpdateStaffRequest req) {
        return ApiResponse.ok(staffService.update(me, id, req), "Cap nhat tai khoan thanh cong.");
    }

    @Operation(summary = "Lock (isActive=false) or unlock (isActive=true) a staff account")
    @PatchMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> setStatus(@AuthenticationPrincipal AuthUser me,
                                                         @PathVariable String id,
                                                         @Valid @RequestBody ActiveRequest req) {
        return ApiResponse.ok(staffService.setActive(me, id, req.isActive()),
                req.isActive() ? "Da mo khoa tai khoan." : "Da khoa tai khoan.");
    }

    @Operation(summary = "Issue a new temporary password by email (staff must change it at next login)")
    @RateLimit(limit = 10, windowSeconds = 600)
    @PostMapping("/{id}/reset-password")
    public ResponseEntity<Map<String, Object>> resetPassword(@AuthenticationPrincipal AuthUser me,
                                                             @PathVariable String id) {
        staffService.resetPassword(me, id);
        return ApiResponse.message("Da gui mat khau tam thoi moi qua email cua nhan vien.");
    }
}
