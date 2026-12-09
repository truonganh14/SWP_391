package com.dineaura.controller;

import com.dineaura.dto.request.BranchRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.security.AuthUser;
import com.dineaura.service.BranchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 buoc 2: Owner tao va quan ly chi nhanh trong nha hang cua minh. */
@Tag(name = "Owner - Branch")
@RestController
@RequestMapping("/api/owner/branches")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
public class OwnerBranchController {
    private final BranchService branchService;

    @Operation(summary = "List branches of my restaurant")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(branchService.listMine(me));
    }

    @Operation(summary = "Get one of my branches")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return ApiResponse.ok(branchService.getMine(me, id));
    }

    @Operation(summary = "Create a branch (limited by the current plan's maxBranches)")
    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@AuthenticationPrincipal AuthUser me,
                                                      @Valid @RequestBody BranchRequest req) {
        return ApiResponse.created(branchService.create(me, req));
    }

    @Operation(summary = "Update one of my branches")
    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> update(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                      @Valid @RequestBody BranchRequest req) {
        return ApiResponse.ok(branchService.updateMine(me, id, req), "Cap nhat chi nhanh thanh cong.");
    }
}
