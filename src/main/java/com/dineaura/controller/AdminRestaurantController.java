package com.dineaura.controller;

import com.dineaura.dto.request.RestaurantStatusRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.service.RestaurantService;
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

/** WF1 buoc 4: Super Admin xem va duyet / khoa nha hang. (/api/admin/** da gioi han role ADMIN.) */
@Tag(name = "Admin - Restaurant")
@RestController
@RequestMapping("/api/admin/restaurants")
@RequiredArgsConstructor
public class AdminRestaurantController {
    private final RestaurantService restaurantService;

    @Operation(summary = "List restaurants, filter by status (active|inactive) and name")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(restaurantService.adminPage(status, keyword, page, limit));
    }

    @Operation(summary = "Get a restaurant")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable String id) {
        return ApiResponse.ok(restaurantService.adminGet(id));
    }

    @Operation(summary = "Unlock (active) or lock (inactive) a restaurant")
    @PatchMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> setStatus(@PathVariable String id,
                                                         @Valid @RequestBody RestaurantStatusRequest req) {
        return ApiResponse.ok(restaurantService.adminSetStatus(id, req.status()),
                "Cap nhat trang thai nha hang thanh cong.");
    }
}
