package com.dineaura.payment;

import com.dineaura.common.ApiException;
import com.dineaura.common.ApiResponse;
import com.dineaura.customer.GuestTokenService;
import com.dineaura.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
@RequiredArgsConstructor
class PaymentController {
    private final PaymentQueryService queries;
    private final PaymentLifecycleService lifecycle;
    private final PaymentRevenueService reports;
    private final BranchAnalyticsService branchAnalytics;
    private final PaymentAnalyticsService analytics;

    record Cash(@Positive long received, @Positive long expectedTotal) {}
    record Manual(@Positive long amount, @NotBlank @Size(max = 120) String bankReference) {}
    record InvoiceView(Invoice invoice, Payment payment) {}

    @GetMapping("/context")
    Object context(@AuthenticationPrincipal AuthUser user) {
        return ApiResponse.ok(Map.of("role", user.role(), "branches", queries.listBranches()));
    }

    @GetMapping("/branches/{branchId}/tables")
    Object tables(@PathVariable String branchId) {
        return ApiResponse.ok(queries.listTables(branchId));
    }

    @GetMapping("/branches/{branchId}/tables/{tableId}/sessions")
    Object tableSessions(@PathVariable String branchId, @PathVariable String tableId) {
        return ApiResponse.ok(queries.listSessions(branchId, tableId));
    }

    @GetMapping("/sessions/{sessionId}/invoice")
    Object invoice(@PathVariable String sessionId) {
        var session = queries.requireSession(sessionId);
        Payment paid = lifecycle.paidForSession(session.getId());
        if (paid != null) return ApiResponse.ok(new InvoiceView(paid.getInvoice(), paid));
        return ApiResponse.ok(new InvoiceView(lifecycle.invoice(session), null));
    }

    @PostMapping("/sessions/{sessionId}/cash")
    Object cash(@AuthenticationPrincipal AuthUser user, @PathVariable String sessionId,
                @Valid @RequestBody Cash request) {
        return ApiResponse.ok(lifecycle.payCash(queries.requireSession(sessionId), user.id(),
                request.received(), request.expectedTotal()));
    }

    @PostMapping("/sessions/{sessionId}/qr")
    Object qr(@PathVariable String sessionId) {
        return ApiResponse.ok(lifecycle.orderCheckout(queries.requireSession(sessionId)));
    }

    @GetMapping("/sessions/{sessionId}/transfers")
    Object transfers(@PathVariable String sessionId) {
        return ApiResponse.ok(queries.listTransfers(sessionId));
    }

    @PostMapping("/{paymentId}/confirm")
    Object manual(@AuthenticationPrincipal AuthUser user, @PathVariable String paymentId,
                  @Valid @RequestBody Manual request) {
        Payment payment = queries.requireOrderPayment(paymentId);
        return ApiResponse.ok(lifecycle.confirm(payment, request.amount(), user.id(), request.bankReference(), null));
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    Object report(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) String branchId,
                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(reports.report(user, branchId, from, to));
    }

    @GetMapping("/analytics")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    Object analytics(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) String branchId,
                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(analytics.report(user, branchId, from, to));
    }

    @GetMapping("/analytics/cell-payments")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    Object analyticsCellPayments(@AuthenticationPrincipal AuthUser user,
                                 @RequestParam(required = false) String branchId,
                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                 @RequestParam int dayIndex, @RequestParam int hour) {
        return ApiResponse.ok(analytics.cellPayments(user, branchId, from, to, dayIndex, hour));
    }

    @GetMapping("/branches/{branchId}/analytics")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    Object branchReport(@PathVariable String branchId, @RequestParam(defaultValue = "7d") String period) {
        return ApiResponse.ok(branchAnalytics.report(branchId, period));
    }

    @GetMapping("/branches/{branchId}/analytics/cell-payments")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    Object branchCellPayments(@PathVariable String branchId,
                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                              @RequestParam int dayIndex, @RequestParam int hour) {
        return ApiResponse.ok(branchAnalytics.cellPayments(branchId, from, to, dayIndex, hour));
    }
}

@RestController
@RequestMapping("/api/customer/checkout")
@RequiredArgsConstructor
class GuestPaymentController {
    private final GuestTokenService tokens;
    private final PaymentQueryService queries;

    @GetMapping("/{paymentId}")
    Object status(@RequestHeader(value = "Authorization", required = false) String authorization,
                  @PathVariable String paymentId) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("REQUIRE_GUEST_TOKEN", "Cần token của phiên bàn.");
        }
        var guest = tokens.parse(authorization.substring(7).trim());
        return ApiResponse.ok(queries.loadGuestStatus(guest, paymentId));
    }
}
