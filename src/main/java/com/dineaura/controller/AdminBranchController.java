package com.dineaura.controller;

import com.dineaura.dto.request.ActiveRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.service.BranchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 buoc 4: Super Admin xem va bat / tat chi nhanh. (/api/admin/** da gioi han role ADMIN.) */
@Tag(name = "Admin - Branch")
@RestController
@RequestMapping("/api/admin/branches")
@RequiredArgsConstructor
public class AdminBranchController {
    private final BranchService branchService;

    @Operation(summary = "List branches, filter by restaurant, active flag and name/address")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String restaurantId,
                                                    @RequestParam(required = false) Boolean isActive,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(branchService.adminPage(restaurantId, isActive, keyword, page, limit));
    }

    @Operation(summary = "Activate or deactivate a branch")
    @PatchMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> setStatus(@PathVariable String id,
                                                         @Valid @RequestBody ActiveRequest req) {
        return ApiResponse.ok(branchService.adminSetActive(id, req.isActive()),
                "Cap nhat trang thai chi nhanh thanh cong.");
    }
}
