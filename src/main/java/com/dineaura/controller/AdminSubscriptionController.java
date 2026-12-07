package com.dineaura.controller;

import com.dineaura.dto.request.RejectRequest;
import com.dineaura.dto.request.ReviewRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.security.AuthUser;
import com.dineaura.service.PlanRegistrationService;
import com.dineaura.service.SubscriptionService;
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

/** WF1 buoc 4: Super Admin duyet / tu choi yeu cau dang ky goi; duyet thi he thong kich hoat goi. */
@Tag(name = "Admin - Plan registration & subscription")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminSubscriptionController {
    private final PlanRegistrationService registrationService;
    private final SubscriptionService subscriptionService;

    @Operation(summary = "List plan registration requests (filter by status, restaurant)")
    @GetMapping("/plan-registrations")
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String restaurantId,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(registrationService.adminPage(status, restaurantId, page, limit));
    }

    @Operation(summary = "Get a plan registration request")
    @GetMapping("/plan-registrations/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable String id) {
        return ApiResponse.ok(registrationService.adminGet(id));
    }

    @Operation(summary = "Approve a request: activates the subscription and records the payment")
    @PatchMapping("/plan-registrations/{id}/approve")
    public ResponseEntity<Map<String, Object>> approve(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                       @Valid @RequestBody(required = false) ReviewRequest req) {
        return ApiResponse.ok(registrationService.approve(me, id, req),
                "Da duyet yeu cau va kich hoat goi.");
    }

    @Operation(summary = "Reject a request with a reason")
    @PatchMapping("/plan-registrations/{id}/reject")
    public ResponseEntity<Map<String, Object>> reject(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                      @Valid @RequestBody RejectRequest req) {
        return ApiResponse.ok(registrationService.reject(me, id, req.reason()), "Da tu choi yeu cau.");
    }

    @Operation(summary = "List subscriptions (filter by restaurant, status active|expired|replaced)")
    @GetMapping("/subscriptions")
    public ResponseEntity<Map<String, Object>> subscriptions(@RequestParam(required = false) String restaurantId,
                                                             @RequestParam(required = false) String status,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(subscriptionService.adminPage(restaurantId, status, page, limit));
    }
}
