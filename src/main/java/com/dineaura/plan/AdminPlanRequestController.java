package com.dineaura.plan;

import com.dineaura.common.ApiResponse;
import com.dineaura.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 - ADMIN duyet / tu choi yeu cau mua goi va xem lich su kich hoat. */
@Tag(name = "Admin - Yeu cau goi dich vu")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminPlanRequestController {
    private final PlanRequestService requests;

    public record RejectRequest(@NotBlank @Size(max = 500) String reason) {
    }

    @Operation(summary = "Danh sach yeu cau mua goi", description = "status: PENDING|APPROVED|REJECTED")
    @GetMapping("/plan-requests")
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String restaurantId,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(requests.list(status, restaurantId, page, limit));
    }

    @Operation(summary = "Duyet yeu cau: kich hoat / gia han goi cho nha hang")
    @PostMapping("/plan-requests/{id}/approve")
    public ResponseEntity<Map<String, Object>> approve(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return ApiResponse.ok(requests.approve(id, me.id()), "Da duyet va kich hoat goi.");
    }

    @Operation(summary = "Tu choi yeu cau, kem ly do")
    @PostMapping("/plan-requests/{id}/reject")
    public ResponseEntity<Map<String, Object>> reject(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                      @Valid @RequestBody RejectRequest req) {
        return ApiResponse.ok(requests.reject(id, me.id(), req.reason()), "Da tu choi yeu cau.");
    }

    @Operation(summary = "Lich su kich hoat goi toan he thong")
    @GetMapping("/plan-history")
    public ResponseEntity<Map<String, Object>> history(@RequestParam(required = false) String restaurantId,
                                                       @RequestParam(required = false) Integer page,
                                                       @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(requests.activationHistory(restaurantId, page, limit));
    }
}
