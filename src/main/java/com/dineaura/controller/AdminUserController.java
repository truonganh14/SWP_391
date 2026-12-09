package com.dineaura.controller;

import com.dineaura.dto.request.ActiveRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.security.AuthUser;
import com.dineaura.service.AdminUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Super Admin quan ly tai khoan (muc 12). /api/admin/** da gioi han role ADMIN. */
@Tag(name = "Admin - Accounts")
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {
    private final AdminUserService adminUserService;

    @Operation(summary = "List accounts, filter by role, status (active|inactive|banned), restaurantId, verified, keyword")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String role,
                                                    @RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String restaurantId,
                                                    @RequestParam(required = false) Boolean verified,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(adminUserService.page(role, status, restaurantId, keyword, verified, page, limit));
    }

    @Operation(summary = "Get an account")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable String id) {
        return ApiResponse.ok(adminUserService.get(id));
    }

    @Operation(summary = "Lock (isActive=false, status becomes banned) or unlock (isActive=true) an account")
    @PatchMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> setStatus(@AuthenticationPrincipal AuthUser me,
                                                         @PathVariable String id,
                                                         @Valid @RequestBody ActiveRequest req) {
        return ApiResponse.ok(adminUserService.setActive(me, id, req.isActive()),
                req.isActive() ? "Da mo khoa tai khoan." : "Da khoa tai khoan.");
    }
}
