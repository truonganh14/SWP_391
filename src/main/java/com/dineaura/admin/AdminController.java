package com.dineaura.admin;

import com.dineaura.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 - API admin: dashboard, nha hang, tai khoan. (Goi dich vu: plan/AdminPlanController.) */
@Tag(name = "Admin")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {
    private final AdminDashboardService dashboard;
    private final AdminRestaurantService restaurants;
    private final AdminUserService users;
    private final AdminTransactionService transactions;

    public record StatusRequest(@NotBlank String status) {
    }


    @Operation(summary = "So lieu tong")
    @GetMapping("/dashboard")
    public ResponseEntity<Map<String, Object>> dashboard() {
        return ApiResponse.ok(dashboard.summary());
    }

    // ---------- Nha hang ----------

    @Operation(summary = "Danh sach nha hang", description = "status: active|inactive. planState: active|expiring(<=7 ngay)|expired|none. planId: loc theo goi.")
    @GetMapping("/restaurants")
    public ResponseEntity<Map<String, Object>> restaurants(@RequestParam(required = false) String q,
                                                           @RequestParam(required = false) String status,
                                                           @RequestParam(required = false) String planState,
                                                           @RequestParam(required = false) String planId,
                                                           @RequestParam(required = false) Integer page,
                                                           @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(restaurants.list(q, status, planState, planId, page, limit));
    }

    @Operation(summary = "Chi tiet nha hang")
    @GetMapping("/restaurants/{id}")
    public ResponseEntity<Map<String, Object>> restaurant(@PathVariable String id) {
        return ApiResponse.ok(restaurants.detail(id));
    }

    @Operation(summary = "Khoa / mo nha hang", description = "status: active (mo) hoac inactive (khoa).")
    @PatchMapping("/restaurants/{id}/status")
    public ResponseEntity<Map<String, Object>> restaurantStatus(@PathVariable String id,
                                                                @Valid @RequestBody StatusRequest req) {
        return ApiResponse.ok(restaurants.setStatus(id, req.status()), "Da cap nhat trang thai nha hang.");
    }

    // ---------- Tai khoan ----------

    @Operation(summary = "Danh sach tai khoan", description = "role: ADMIN|OWNER|MANAGER|STAFF|KDS. status: active|inactive|banned.")
    @GetMapping("/users")
    public ResponseEntity<Map<String, Object>> users(@RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String role,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(users.list(q, role, status, page, limit));
    }

    @Operation(summary = "Chi tiet tai khoan")
    @GetMapping("/users/{id}")
    public ResponseEntity<Map<String, Object>> user(@PathVariable String id) {
        return ApiResponse.ok(users.detail(id));
    }

    @Operation(summary = "Khoa / mo tai khoan", description = "status: active hoac banned.")
    @PatchMapping("/users/{id}/status")
    public ResponseEntity<Map<String, Object>> userStatus(@PathVariable String id,
                                                          @Valid @RequestBody StatusRequest req) {
        return ApiResponse.ok(users.setStatus(id, req.status()), "Da cap nhat trang thai tai khoan.");
    }

    @Operation(summary = "Mo khoa tam (do nhap sai mat khau)")
    @PostMapping("/users/{id}/unlock")
    public ResponseEntity<Map<String, Object>> unlock(@PathVariable String id) {
        return ApiResponse.ok(users.unlock(id), "Da mo khoa tai khoan.");
    }

    // ---------- Giao dich thanh toan goi (chi doc) ----------

    @Operation(summary = "Lich su thanh toan goi toan he thong",
            description = "q: ma giao dich / ten nha hang / chu nha hang. plan: ten goi. from, to: yyyy-MM-dd (gio VN, bao gom ca ngay to).")
    @GetMapping("/transactions")
    public ResponseEntity<Map<String, Object>> transactions(@RequestParam(required = false) String q,
                                                            @RequestParam(required = false) String plan,
                                                            @RequestParam(required = false) String restaurantId,
                                                            @RequestParam(required = false) String from,
                                                            @RequestParam(required = false) String to,
                                                            @RequestParam(required = false) Integer page,
                                                            @RequestParam(required = false) Integer limit) {
        return ApiResponse.page(transactions.list(q, plan, restaurantId, from, to, page, limit));
    }

    @Operation(summary = "Tong hop giao dich theo bo loc", description = "Tong tien, so giao dich, trung binh, doanh thu tung goi.")
    @GetMapping("/transactions/summary")
    public ResponseEntity<Map<String, Object>> transactionSummary(@RequestParam(required = false) String q,
                                                                  @RequestParam(required = false) String plan,
                                                            @RequestParam(required = false) String restaurantId,
                                                                  @RequestParam(required = false) String from,
                                                                  @RequestParam(required = false) String to) {
        return ApiResponse.ok(transactions.summary(q, plan, restaurantId, from, to));
    }

    @Operation(summary = "Xuat CSV giao dich theo bo loc")
    @GetMapping("/transactions/export")
    public ResponseEntity<String> exportTransactions(@RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String plan,
                                                            @RequestParam(required = false) String restaurantId,
                                                     @RequestParam(required = false) String from,
                                                     @RequestParam(required = false) String to) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"giao-dich-goi.csv\"")
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .body(transactions.exportCsv(q, plan, restaurantId, from, to));
    }
}
