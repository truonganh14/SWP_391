package com.dineaura.controller;

import com.dineaura.dto.request.BranchPayload;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.exception.ApiException;
import com.dineaura.security.AuthUser;
import com.dineaura.service.BranchManagementService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Chi nhanh theo hop dong cua frontend chinh (giong backend Express cu): Owner quan ly moi chi nhanh cua nha hang,
 * Manager chi xem / sua chi nhanh minh phu trach.
 *
 * <p>Body nhan dang JSON "long" ({@link BranchPayload}): id chi nhanh o {@code PUT /api/branches/} nam trong body
 * ({@code id} / {@code branchId} / {@code _id}), gio mo cua o {@code openningHours} hoac {@code openingHours},
 * truong nao vang mat thi giu nguyen. Chi tiet tung route xem docs/wf1-api.md muc 7.
 */
@Tag(name = "Branches")
@RestController
@RequestMapping("/api/branches")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@RequiredArgsConstructor
public class BranchController {
    private final BranchManagementService branchService;

    @Operation(summary = "Owner: all branches of the restaurant; Manager: the branches they manage")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(branchService.list(me), "Branches fetched successfully!");
    }

    @Operation(summary = "Get one branch (with managers, staff / KDS / table counts, bank account)")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return ApiResponse.ok(branchService.get(me, id), "Branch fetched successfully!");
    }

    @Operation(summary = "Create a branch (Owner). Body: name, address, phone, openningHours[], customBankAccount?")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@AuthenticationPrincipal AuthUser me,
                                                      @RequestBody JsonNode body) {
        return ApiResponse.of(HttpStatus.CREATED, "Branch created successfully!",
                branchService.create(me, BranchPayload.from(body)));
    }

    @Operation(summary = "Update a branch; the branch id is in the body (id / branchId / _id). Partial update")
    @PutMapping
    public ResponseEntity<Map<String, Object>> updateByBodyId(@AuthenticationPrincipal AuthUser me,
                                                              @RequestBody JsonNode body) {
        BranchPayload payload = BranchPayload.from(body);
        if (payload.id() == null) {
            throw ApiException.badRequest("INVALID_ID", "Thieu id chi nhanh trong body (id / branchId / _id).");
        }
        return ApiResponse.ok(branchService.update(me, null, payload), "Branch updated successfully!");
    }

    @Operation(summary = "Update a branch by path id. Partial update, e.g. only { customBankAccount }")
    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> update(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                      @RequestBody JsonNode body) {
        return ApiResponse.ok(branchService.update(me, id, BranchPayload.from(body)), "Branch updated successfully!");
    }

    @Operation(summary = "Activate / deactivate a branch (Owner). Body: { isActive }")
    @PreAuthorize("hasRole('OWNER')")
    @PutMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> setStatus(@AuthenticationPrincipal AuthUser me,
                                                         @PathVariable String id, @RequestBody JsonNode body) {
        JsonNode flag = body == null ? null : body.get("isActive");
        if (flag == null || !flag.isBoolean()) {
            throw ApiException.badRequest("INVALID_FIELDS", "isActive phai la true hoac false.");
        }
        boolean active = flag.asBoolean();
        return ApiResponse.ok(branchService.setActive(me, id, active),
                "Branch " + (active ? "activated" : "deactivated") + " successfully!");
    }

    @Operation(summary = "Deactivate a branch (Owner)")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/{id}/deactive")
    public ResponseEntity<Map<String, Object>> deactivate(@AuthenticationPrincipal AuthUser me,
                                                          @PathVariable String id) {
        return ApiResponse.ok(branchService.setActive(me, id, false), "Branch deactivated successfully!");
    }

    @Operation(summary = "Activate a branch (Owner)")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/{id}/active")
    public ResponseEntity<Map<String, Object>> activate(@AuthenticationPrincipal AuthUser me,
                                                        @PathVariable String id) {
        return ApiResponse.ok(branchService.setActive(me, id, true), "Branch activated successfully!");
    }

    @Operation(summary = "Assign a MANAGER account to a branch (Owner). Body: { branchId, managerId }. Idempotent")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/managers")
    public ResponseEntity<Map<String, Object>> assignManager(@AuthenticationPrincipal AuthUser me,
                                                             @RequestBody JsonNode body) {
        String branchId = text(body, "branchId");
        String managerId = text(body, "managerId");
        if (branchId == null || managerId == null) {
            throw ApiException.badRequest("INVALID_FIELDS", "Can co branchId va managerId.");
        }
        return ApiResponse.ok(branchService.assignManager(me, branchId, managerId), "New manager added successfully!");
    }

    @Operation(summary = "Delete a branch (Owner, soft delete)")
    @PreAuthorize("hasRole('OWNER')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> delete(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        branchService.delete(me, id);
        return ApiResponse.message("Branch deleted successfully!");
    }

    @Operation(summary = "Remove the branch's own bank account so receipts use the restaurant default (Owner)")
    @PreAuthorize("hasRole('OWNER')")
    @DeleteMapping("/{id}/bank-account")
    public ResponseEntity<Map<String, Object>> deleteBankAccount(@AuthenticationPrincipal AuthUser me,
                                                                 @PathVariable String id) {
        return ApiResponse.ok(branchService.deleteBankAccount(me, id), "Custom bank account deleted successfully!");
    }

    private static String text(JsonNode body, String field) {
        JsonNode v = body == null ? null : body.get(field);
        if (v == null || v.isNull() || v.isContainerNode() || v.asText().isBlank()) return null;
        return v.asText().trim();
    }
}
