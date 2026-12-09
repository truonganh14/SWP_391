package com.dineaura.controller;

import com.dineaura.dto.request.RegisterPlanRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.security.AuthUser;
import com.dineaura.service.PlanRegistrationService;
import com.dineaura.service.SubscriptionService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** WF1 buoc 3: Owner chon goi, gui yeu cau dang ky va theo doi goi dang hoat dong. */
@Tag(name = "Owner - Subscription")
@RestController
@RequestMapping("/api/owner")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
public class OwnerSubscriptionController {
    private final PlanRegistrationService registrationService;
    private final SubscriptionService subscriptionService;

    @Operation(summary = "Send a plan registration request for my restaurant")
    @PostMapping("/plan-registrations")
    public ResponseEntity<Map<String, Object>> register(@AuthenticationPrincipal AuthUser me,
                                                        @Valid @RequestBody RegisterPlanRequest req) {
        return ApiResponse.created(registrationService.submit(me, req));
    }

    @Operation(summary = "List my plan registration requests")
    @GetMapping("/plan-registrations")
    public ResponseEntity<Map<String, Object>> myRegistrations(@AuthenticationPrincipal AuthUser me,
                                                               @RequestParam(required = false) Integer page,
                                                               @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(registrationService.listMine(me, page, limit));
    }

    @Operation(summary = "Cancel one of my pending requests")
    @PatchMapping("/plan-registrations/{id}/cancel")
    public ResponseEntity<Map<String, Object>> cancel(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return ApiResponse.ok(registrationService.cancel(me, id), "Da huy yeu cau dang ky.");
    }

    @Operation(summary = "My restaurant's current subscription (data is null when there is none)")
    @GetMapping("/subscription")
    public ResponseEntity<Map<String, Object>> current(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(me.restaurantId() == null ? null : subscriptionService.currentView(me.restaurantId()));
    }

    @Operation(summary = "My restaurant's subscription history, newest first")
    @GetMapping("/subscription/history")
    public ResponseEntity<Map<String, Object>> history(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(me.restaurantId() == null ? List.of()
                : subscriptionService.history(me.restaurantId()));
    }
}
