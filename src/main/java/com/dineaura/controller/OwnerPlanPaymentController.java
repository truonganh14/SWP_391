package com.dineaura.controller;

import com.dineaura.dto.response.ApiResponse;
import com.dineaura.security.AuthUser;
import com.dineaura.service.PlanPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Owner xem lich su thanh toan goi dich vu cua nha hang minh. */
@Tag(name = "Owner - Plan payments")
@RestController
@RequestMapping("/api/owner/payments")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
public class OwnerPlanPaymentController {
    private final PlanPaymentService paymentService;

    @Operation(summary = "My restaurant's plan payment history, newest first")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthUser me,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(paymentService.listMine(me, page, limit));
    }

    @Operation(summary = "Get one of my plan payments")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return ApiResponse.ok(paymentService.getMine(me, id));
    }
}
