package com.dineaura.controller;

import com.dineaura.dto.response.ApiResponse;
import com.dineaura.service.PlanPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Super Admin xem lich su thanh toan goi cua moi nha hang. /api/admin/** da gioi han role ADMIN. */
@Tag(name = "Admin - Plan payments")
@RestController
@RequestMapping("/api/admin/payments")
@RequiredArgsConstructor
public class AdminPlanPaymentController {
    private final PlanPaymentService paymentService;

    @Operation(summary = "Plan payment history; filter by restaurantId, method, from/to (yyyy-MM-dd, VN time)")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String restaurantId,
                                                    @RequestParam(required = false) String method,
                                                    @RequestParam(required = false) String from,
                                                    @RequestParam(required = false) String to,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(paymentService.adminPage(restaurantId, method, from, to, page, limit));
    }

    @Operation(summary = "Get a plan payment")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable String id) {
        return ApiResponse.ok(paymentService.adminGet(id));
    }
}
