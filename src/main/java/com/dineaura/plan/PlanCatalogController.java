package com.dineaura.plan;

import com.dineaura.common.ApiResponse;
import com.dineaura.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 - OWNER xem (chi doc) cac goi dich vu ADMIN dang ban. Mua/gia han do ADMIN kich hoat thu cong. */
@Tag(name = "Owner - Goi dich vu")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/plans")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
public class PlanCatalogController {
    private final PlanService plans;

    @Operation(summary = "Danh sach goi dang ban (kem goi hien tai cua nha hang)")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(plans.catalog(me.restaurantId()));
    }
}
