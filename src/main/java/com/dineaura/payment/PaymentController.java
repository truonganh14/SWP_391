package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.ApiResponse;
import com.dineaura.customer.GuestSession;
import com.dineaura.customer.GuestSessionRepository;
import com.dineaura.customer.GuestTokenService;
import com.dineaura.security.AuthUser;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@RestController
@RequestMapping("/api/payments")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
@RequiredArgsConstructor
class PaymentController {
    private final PaymentAccess access;
    private final PaymentBankService bank;
    private final PaymentLifecycleService lifecycle;
    private final PaymentRepository payments;
    private final GuestSessionRepository sessions;
    private final PaymentRevenueService reports;
    private final MongoTemplate mongo;

    record Cash(@Positive long received, @Positive long expectedTotal) {}
    record Manual(@Positive long amount, @NotBlank @Size(max = 120) String bankReference) {}

    @GetMapping("/context")
    Object context(@AuthenticationPrincipal AuthUser user) {
        String id = access.restaurant(user).getId();
        var branches = query(where("restaurantId").is(id).and("isDeleted").ne(true));
        if (!user.is(Role.OWNER)) branches.addCriteria(where("id").is(user.branchId()));
        return ApiResponse.ok(Map.of("role", user.role(), "branches", mongo.find(branches, Branch.class).stream()
                .map(branch -> Map.of("id", branch.getId(),
                        "name", Objects.requireNonNullElse(branch.getName(), branch.getId()))).toList()));
    }

    @GetMapping("/branches/{branchId}/tables")
    Object tables(@AuthenticationPrincipal AuthUser user, @PathVariable String branchId) {
        Branch branch = access.branch(user, branchId);
        return ApiResponse.ok(mongo.find(query(where("branchId").is(branchId)
                .and("restaurantId").is(branch.getRestaurantId())), Table.class));
    }

    @GetMapping("/branches/{branchId}/tables/{tableId}/sessions")
    Object tableSessions(@AuthenticationPrincipal AuthUser user, @PathVariable String branchId,
                         @PathVariable String tableId) {
        Branch branch = access.branch(user, branchId);
        return ApiResponse.ok(mongo.find(query(where("tableId").is(tableId).and("branchId").is(branchId)
                        .and("restaurantId").is(branch.getRestaurantId()))
                .with(Sort.by(Sort.Direction.DESC, "createdAt")).limit(25), GuestSession.class));
    }

    @GetMapping("/sessions/{sessionId}/invoice")
    Object invoice(@AuthenticationPrincipal AuthUser user, @PathVariable String sessionId) {
        GuestSession session = session(user, sessionId);
        Payment paid = lifecycle.paidForSession(sessionId);
        if (paid != null) return ApiResponse.ok(new InvoiceView(paid.getInvoice(), paid));
        return ApiResponse.ok(new InvoiceView(lifecycle.invoice(session), null));
    }

    @PostMapping("/sessions/{sessionId}/cash")
    Object cash(@AuthenticationPrincipal AuthUser user, @PathVariable String sessionId,
                @Valid @RequestBody Cash request) {
        return ApiResponse.ok(lifecycle.payCash(session(user, sessionId), user.id(),
                request.received(), request.expectedTotal()));
    }

    @PostMapping("/sessions/{sessionId}/qr")
    Object qr(@AuthenticationPrincipal AuthUser user, @PathVariable String sessionId) {
        return ApiResponse.ok(lifecycle.orderCheckout(session(user, sessionId)));
    }

    @GetMapping("/sessions/{sessionId}/transfers")
    Object transfers(@AuthenticationPrincipal AuthUser user, @PathVariable String sessionId) {
        session(user, sessionId);
        return ApiResponse.ok(mongo.find(query(where("sessionId").is(sessionId).and("method").is(Payment.METHOD_ONLINE))
                .with(Sort.by(Sort.Direction.DESC, "createdAt")).limit(25), Payment.class));
    }

    @PostMapping("/{paymentId}/confirm")
    Object manual(@AuthenticationPrincipal AuthUser user, @PathVariable String paymentId,
                  @Valid @RequestBody Manual request) {
        Payment payment = orderPayment(user, paymentId);
        return ApiResponse.ok(lifecycle.confirm(payment, request.amount(), user.id(),
                request.bankReference(), null));
    }

    @GetMapping("/bank")
    Object defaultBank(@AuthenticationPrincipal AuthUser user) {
        return ApiResponse.ok(bank.read(user, null));
    }

    @PutMapping("/bank")
    Object saveDefaultBank(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody PaymentBankService.Input input) {
        return ApiResponse.ok(bank.save(user, null, input));
    }

    @GetMapping("/branches/{branchId}/bank")
    Object branchBank(@AuthenticationPrincipal AuthUser user, @PathVariable String branchId) {
        return ApiResponse.ok(bank.read(user, branchId));
    }

    @PutMapping("/branches/{branchId}/bank")
    Object saveBranchBank(@AuthenticationPrincipal AuthUser user, @PathVariable String branchId,
                          @Valid @RequestBody PaymentBankService.Input input) {
        return ApiResponse.ok(bank.save(user, branchId, input));
    }

    @DeleteMapping("/branches/{branchId}/bank")
    Object resetBranchBank(@AuthenticationPrincipal AuthUser user, @PathVariable String branchId) {
        return ApiResponse.ok(bank.reset(user, branchId));
    }

    @GetMapping("/reports")
    Object report(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) String branchId,
                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(reports.report(user, branchId, from, to));
    }

    private GuestSession session(AuthUser user, String id) {
        GuestSession session = sessions.findById(id)
                .orElseThrow(() -> ApiException.notFound("SESSION_NOT_FOUND", "Không tìm thấy phiên."));
        Branch branch = access.branch(user, session.getBranchId());
        if (!branch.getRestaurantId().equals(session.getRestaurantId())) {
            throw ApiException.forbidden("Phiên không thuộc nhà hàng của bạn.");
        }
        return session;
    }

    private Payment orderPayment(AuthUser user, String id) {
        Payment payment = payments.findById(id).filter(p -> Payment.TYPE_ORDER.equals(p.getPaymentType()))
                .orElseThrow(() -> ApiException.notFound("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch bàn."));
        Branch branch = access.branch(user, payment.getBranchId());
        if (!branch.getRestaurantId().equals(payment.getRestaurantId())) {
            throw ApiException.forbidden("Giao dịch không thuộc nhà hàng của bạn.");
        }
        return payment;
    }

    record InvoiceView(Invoice invoice, Payment payment) {}
}

@RestController
@RequestMapping("/api/customer/checkout")
@RequiredArgsConstructor
class GuestPaymentController {
    private final GuestTokenService tokens;
    private final PaymentRepository payments;

    @GetMapping("/{paymentId}")
    Object status(@RequestHeader(value = "Authorization", required = false) String authorization,
                  @PathVariable String paymentId) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("REQUIRE_GUEST_TOKEN", "Cần token của phiên bàn.");
        }
        var guest = tokens.parse(authorization.substring(7).trim());
        Payment attempt = payments.findById(paymentId)
                .filter(payment -> Payment.TYPE_ORDER.equals(payment.getPaymentType())
                        && guest.sessionId() != null && guest.sessionId().equals(payment.getSessionId()))
                .orElseThrow(() -> ApiException.notFound("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch."));
        Payment actual = payments.findFirstBySessionIdAndPaymentSuccessTrueOrderByPaidAtDesc(guest.sessionId())
                .orElse(attempt);
        return ApiResponse.ok(new GuestPaymentStatus(Boolean.TRUE.equals(actual.getPaymentSuccess()),
                actual.getAmount(), actual.getLastFailure()));
    }

    record GuestPaymentStatus(boolean paymentSuccess, Double amount, String lastFailure) {}
}
