package com.dineaura.controller;

import com.dineaura.dto.request.CreateStaffRequest;
import com.dineaura.dto.request.UpdateStaffRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.dto.response.StaffAccountView;
import com.dineaura.exception.ApiException;
import com.dineaura.model.enums.Role;
import com.dineaura.security.AuthUser;
import com.dineaura.security.RequirePlan;
import com.dineaura.service.StaffAccountService;
import com.dineaura.service.UserService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Danh sach / tao / khoa nhan vien theo hop dong cua frontend chinh ({@code /api/users}, giong backend Express cu).
 * Dung chung nghiep vu voi {@code /api/staff-accounts} ({@link StaffAccountService}); {@code /api/users/me} nam o
 * {@link UserController}.
 */
@Tag(name = "Users (staff directory)")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserDirectoryController {
    private final StaffAccountService staffService;
    private final UserService userService;

    @Operation(summary = "List staff accounts. Filters: branchId, role, status (ACTIVE/INACTIVE), name / email / phone (search)")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthUser me,
                                                    @RequestParam(required = false) String role,
                                                    @RequestParam(required = false) String branchId,
                                                    @RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String name,
                                                    @RequestParam(required = false) String email,
                                                    @RequestParam(required = false) String phone,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        // Frontend gui cung mot tu khoa vao name / email / phone: tim trong ca ba truong (OR) cho de dung.
        String keyword = firstNonBlank(email, name, phone);
        return ApiResponse.page(staffService.list(me, role, branchId, status, keyword, page, limit));
    }

    @Operation(summary = "Get a user: yourself, or a staff account you manage")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        if (me.id().equals(id)) {
            return ApiResponse.ok(userService.getProfile(me.id()));
        }
        if (!me.is(Role.OWNER, Role.MANAGER)) {
            throw ApiException.forbidden("Ban khong co quyen xem tai khoan nay.");
        }
        return ApiResponse.ok(staffService.get(me, id));
    }

    @Operation(summary = "Create a MANAGER / STAFF / KDS account; a temporary password is emailed. Body: name, email, phone, role, branchId")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePlan
    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@AuthenticationPrincipal AuthUser me,
                                                      @Valid @RequestBody CreateStaffRequest req) {
        StaffAccountView created = staffService.create(me, req);
        return ApiResponse.of(HttpStatus.CREATED,
                "User created successfully! Please check registered email to get initial password!", created);
    }

    @Operation(summary = "Change a staff account's status (ACTIVE / INACTIVE); name, phone, role, branchId are optional")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> update(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                      @RequestBody JsonNode body) {
        String status = text(body, "status");
        Role newRole = text(body, "role") == null ? null : Role.parse(text(body, "role"));
        UpdateStaffRequest profile = new UpdateStaffRequest(text(body, "name"), text(body, "phone"), newRole,
                text(body, "branchId"));
        boolean hasProfileChange = profile.name() != null || profile.phone() != null || profile.role() != null
                || profile.branchId() != null;
        if (status == null && !hasProfileChange) {
            throw ApiException.badRequest("INVALID_FIELDS", "Can co status (ACTIVE / INACTIVE) de cap nhat.");
        }

        StaffAccountView view = null;
        if (hasProfileChange) view = staffService.update(me, id, profile);
        if (status != null) view = staffService.setActive(me, id, parseActive(status));
        return ApiResponse.ok(view, "User " + (status == null ? "updated" : status.toUpperCase()) + " successfully");
    }

    /** ACTIVE = mo khoa; INACTIVE / DEACTIVE / LOCKED = khoa. Cam (BANNED) chi Super Admin lam duoc. */
    private static boolean parseActive(String status) {
        return switch (status.trim().toUpperCase()) {
            case "ACTIVE" -> true;
            case "INACTIVE", "DEACTIVE", "DEACTIVATE", "DEACTIVATED", "LOCKED" -> false;
            default -> throw ApiException.badRequest("INVALID_STATUS",
                    "status phai la ACTIVE hoac INACTIVE (khoa tai khoan).");
        };
    }

    private static String text(JsonNode body, String field) {
        JsonNode v = body == null ? null : body.get(field);
        if (v == null || v.isNull() || v.isContainerNode() || v.asText().isBlank()) return null;
        return v.asText().trim();
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }
}
