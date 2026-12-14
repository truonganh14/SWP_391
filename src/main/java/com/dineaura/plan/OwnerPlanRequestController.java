package com.dineaura.plan;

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
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 - OWNER gui yeu cau mua/gia han goi va xem lich su cua nha hang minh. */
@Tag(name = "Owner - Yeu cau goi dich vu")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/owner/plan-requests")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
public class OwnerPlanRequestController {
    private final PlanRequestService requests;

    public record CreateRequest(@NotBlank String planId, @NotNull @Min(1) @Max(36) Integer numberOfMonths,
                                @Size(max = 500) String note) {
    }

    @Operation(summary = "Gui yeu cau mua / gia han goi (cho ADMIN duyet)")
    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@AuthenticationPrincipal AuthUser me,
                                                      @Valid @RequestBody CreateRequest req) {
        return ApiResponse.created(requests.create(me.id(), me.restaurantId(), req.planId(),
                req.numberOfMonths(), req.note()));
    }

    @Operation(summary = "Lich su yeu cau va kich hoat goi cua nha hang minh")
    @GetMapping
    public ResponseEntity<Map<String, Object>> history(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(requests.history(me.restaurantId()));
    }
}
