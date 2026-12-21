package com.dineaura.order;

import com.dineaura.common.ApiResponse;
import com.dineaura.order.dto.HistoryFilter;
import com.dineaura.order.dto.ItemStatusRequest;
import com.dineaura.order.dto.StaffUpdateItemRequest;
import com.dineaura.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

/**
 * WF4 - API don hang phia nha hang. Moi API deu theo 1 chi nhanh: /api/branches/{branchId}/...
 *   /orders/...  -> nhan vien (trang "Don theo ban", "Lich su don")
 *   /kitchen/... -> bep (trang "Man hinh bep"); nhan vien cung goi de bao "da mang ra"
 */
@Tag(name = "WF4 Orders & Kitchen")
@RestController
@RequestMapping("/api/branches/{branchId}")
@RequiredArgsConstructor
public class OrderController {
    private static final String FLOOR = "hasAnyRole('OWNER','MANAGER','STAFF')";
    private static final String FLOOR_AND_KITCHEN = "hasAnyRole('OWNER','MANAGER','STAFF','KDS')";

    private final OrderService service;

    // API trang Don theo ban: don chua thanh toan
    @Operation(summary = "Don chua thanh toan cua chi nhanh")
    @PreAuthorize(FLOOR)
    @GetMapping("/orders/active")
    public ResponseEntity<Map<String, Object>> active(@AuthenticationPrincipal AuthUser me,
                                                      @PathVariable String branchId) {
        return ApiResponse.ok(service.activeOrders(me, branchId));
    }

    // API nut Duyet don
    @Operation(summary = "Duyet don: mon pending -> confirmed")
    @PreAuthorize(FLOOR)
    @PutMapping("/orders/{orderId}/confirm")
    public ResponseEntity<Map<String, Object>> confirm(@AuthenticationPrincipal AuthUser me,
                                                       @PathVariable String branchId,
                                                       @PathVariable String orderId) {
        return ApiResponse.ok(service.confirm(me, branchId, orderId), "Da duyet don.");
    }

    // API Staff sua so luong / ghi chu mon
    @Operation(summary = "Sua so luong / ghi chu mon chua nau")
    @PreAuthorize(FLOOR)
    @PutMapping("/orders/items/{itemId}")
    public ResponseEntity<Map<String, Object>> updateItem(@AuthenticationPrincipal AuthUser me,
                                                          @PathVariable String branchId,
                                                          @PathVariable String itemId,
                                                          @Valid @RequestBody StaffUpdateItemRequest req) {
        return ApiResponse.ok(service.updateItem(me, branchId, itemId, req), "Da cap nhat mon.");
    }

    // API Staff huy mon chua nau
    @Operation(summary = "Huy mon chua nau")
    @PreAuthorize(FLOOR)
    @PutMapping("/orders/items/{itemId}/cancel")
    public ResponseEntity<Map<String, Object>> cancelItem(@AuthenticationPrincipal AuthUser me,
                                                          @PathVariable String branchId,
                                                          @PathVariable String itemId) {
        return ApiResponse.ok(service.cancelItem(me, branchId, itemId), "Da huy mon.");
    }

    // API lich su don theo ngay, loc ban / da tra / ten khach
    @Operation(summary = "Lich su don theo ngay (yyyy-MM-dd, mac dinh hom nay); loc them tableId, paid, guest")
    @PreAuthorize(FLOOR)
    @GetMapping("/orders")
    public ResponseEntity<Map<String, Object>> history(
            @AuthenticationPrincipal AuthUser me,
            @PathVariable String branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String tableId,
            @RequestParam(required = false) Boolean paid,
            @RequestParam(required = false) String guest,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(service.history(me, branchId, date, new HistoryFilter(tableId, paid, guest),
                page, limit));
    }

    // API chi tiet 1 don (lich su don)
    @Operation(summary = "Chi tiet 1 don: mon, nguoi dat, tien truoc thue, thue, tong")
    @PreAuthorize(FLOOR)
    @GetMapping("/orders/{orderId}")
    public ResponseEntity<Map<String, Object>> detail(@AuthenticationPrincipal AuthUser me,
                                                      @PathVariable String branchId,
                                                      @PathVariable String orderId) {
        return ApiResponse.ok(service.detail(me, branchId, orderId));
    }

    // API man bep: mon da duyet / dang nau / nau xong
    @Operation(summary = "Hang doi bep: mon confirmed / cooking / ready, dat truoc len truoc")
    @PreAuthorize(FLOOR_AND_KITCHEN)
    @GetMapping("/kitchen/items")
    public ResponseEntity<Map<String, Object>> kitchenQueue(@AuthenticationPrincipal AuthUser me,
                                                            @PathVariable String branchId) {
        return ApiResponse.ok(service.kitchenQueue(me, branchId));
    }

    // API nut Bat dau nau / Nau xong / Da mang ra
    @Operation(summary = "Chuyen mon sang buoc tiep theo: cooking, ready hoac served")
    @PreAuthorize(FLOOR_AND_KITCHEN)
    @PutMapping("/kitchen/items/{itemId}/status")
    public ResponseEntity<Map<String, Object>> moveStatus(@AuthenticationPrincipal AuthUser me,
                                                          @PathVariable String branchId,
                                                          @PathVariable String itemId,
                                                          @Valid @RequestBody ItemStatusRequest req) {
        return ApiResponse.ok(service.moveStatus(me, branchId, itemId, req.status()), "Da cap nhat trang thai.");
    }
}
