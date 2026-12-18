package com.dineaura.restaurant;

import com.dineaura.common.ApiException;
import com.dineaura.common.ApiResponse;
import com.dineaura.security.CurrentUser;
import com.dineaura.user.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** WF1 - Admin: cau hinh tai khoan nhan tien mua goi va xac nhan thu cong khi chua dung Casso. */
@Slf4j
@Tag(name = "Admin")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/admin/billing")
@RequiredArgsConstructor
public class AdminBillingController {
    private final PlatformBillingConfig config;
    private final SubscriptionBilling billing;
    private final BankAccountLookup lookup;
    private final MongoTemplate mongo;

    public record ConfigRequest(@NotBlank @Pattern(regexp = "[0-9]{6}", message = "Mã BIN gồm 6 chữ số") String bankBin,
                                @NotBlank @Pattern(regexp = "[0-9]{6,20}", message = "Số tài khoản gồm 6-20 chữ số") String accountNumber,
                                @NotBlank @jakarta.validation.constraints.Size(min = 2, max = 120) String accountName) {}

    public record LookupRequest(@NotBlank @Pattern(regexp = "[0-9]{6}") String bankPin,
                                @NotBlank @Pattern(regexp = "[0-9]{6,19}") String accountNumber) {}

    @Operation(summary = "Xem cau hinh tai khoan nhan tien mua goi")
    @GetMapping("/config")
    public ResponseEntity<Map<String, Object>> getConfig() {
        return ApiResponse.ok(view(config.effective()));
    }

    @Operation(summary = "Luu cau hinh tai khoan nhan tien mua goi")
    @PutMapping("/config")
    public ResponseEntity<Map<String, Object>> saveConfig(@Valid @RequestBody ConfigRequest req) {
        var saved = config.save(req.bankBin(), req.accountNumber(), req.accountName().strip().toUpperCase(),
                CurrentUser.require().id());
        return ApiResponse.ok(view(saved), "Đã lưu cấu hình thanh toán.");
    }

    @Operation(summary = "Tra ten chu tai khoan qua Casso (tuy chon)")
    @PostMapping("/lookup")
    public ResponseEntity<Map<String, Object>> lookupName(@Valid @RequestBody LookupRequest req) {
        return ApiResponse.ok(Map.of("accountName", lookup.lookup(req.bankPin(), req.accountNumber())));
    }

    @Operation(summary = "Cac yeu cau chuyen khoan mua goi dang cho xac nhan")
    @GetMapping("/pending")
    public ResponseEntity<Map<String, Object>> pending() {
        List<Map<String, Object>> rows = billing.pendingCheckouts().stream().map(r -> {
            var p = r.getSubscriptionCheckout();
            User owner = r.getOwnerId() == null ? null : mongo.findOne(query(where("id").is(r.getOwnerId())), User.class);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", p.code());
            m.put("restaurantId", r.getId());
            m.put("restaurantName", r.getName());
            m.put("ownerEmail", owner == null ? null : owner.getEmail());
            m.put("planName", p.planName());
            m.put("months", p.months());
            m.put("amount", p.amount());
            m.put("createdAt", p.createdAt());
            return m;
        }).toList();
        return ApiResponse.ok(rows);
    }

    @Operation(summary = "Xac nhan thu cong da nhan tien: kich hoat goi")
    @PostMapping("/pending/{code}/confirm")
    public ResponseEntity<Map<String, Object>> confirm(@PathVariable String code) {
        if (!billing.confirmManual(code)) {
            throw ApiException.notFound("PENDING_NOT_FOUND", "Yêu cầu không còn chờ xác nhận.");
        }
        log.info("ADMIN {} xac nhan thu cong yeu cau mua goi {}", CurrentUser.require().id(), code);
        return ApiResponse.message("Đã xác nhận thanh toán và kích hoạt gói.");
    }

    @Operation(summary = "Huy yeu cau chuyen khoan dang cho")
    @DeleteMapping("/pending/{code}")
    public ResponseEntity<Map<String, Object>> cancel(@PathVariable String code) {
        if (!billing.cancelPending(code)) {
            throw ApiException.notFound("PENDING_NOT_FOUND", "Yêu cầu không còn chờ xác nhận.");
        }
        log.info("ADMIN {} huy yeu cau mua goi {}", CurrentUser.require().id(), code);
        return ApiResponse.message("Đã huỷ yêu cầu chuyển khoản.");
    }

    private Map<String, Object> view(PlatformBillingConfig.Settings s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bankBin", s.bankBin() == null ? "" : s.bankBin());
        m.put("accountNumber", s.accountNumber() == null ? "" : s.accountNumber());
        m.put("accountName", s.accountName() == null ? "" : s.accountName());
        m.put("configured", s.configured());
        m.put("source", s.configured() ? s.source() : "none");
        m.put("cassoWebhookConfigured", config.cassoWebhookConfigured());
        return m;
    }
}
