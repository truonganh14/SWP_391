package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.customer.GuestPrincipal;
import com.dineaura.customer.GuestSession;
import com.dineaura.customer.GuestSessionRepository;
import com.dineaura.table.Table;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
class PaymentQueryService {
    private final TenantService tenants;
    private final GuestSessionRepository sessions;
    private final PaymentRepository payments;
    private final MongoTemplate mongo;

    record BranchOption(String id, String name) {}
    record GuestPaymentStatus(boolean paymentSuccess, Double amount, String lastFailure) {}

    List<BranchOption> listBranches() {
        String restaurantId = tenants.getCurrentRestaurantId();
        var filter = query(where("restaurantId").is(restaurantId).and("isDeleted").ne(true)
                .and("id").in(tenants.getAccessibleBranchIds())).with(Sort.by("name"));
        return mongo.find(filter, Branch.class).stream().map(PaymentQueryService::branchOption).toList();
    }

    List<Table> listTables(String branchId) {
        Branch branch = tenants.requireBranch(branchId);
        return mongo.find(query(where("branchId").is(branch.getId())
                .and("restaurantId").is(branch.getRestaurantId())), Table.class);
    }

    List<GuestSession> listSessions(String branchId, String tableId) {
        Branch branch = tenants.requireBranch(branchId);
        var filter = query(where("tableId").is(tableId).and("branchId").is(branch.getId())
                .and("restaurantId").is(branch.getRestaurantId()));
        return mongo.find(filter.with(Sort.by(Sort.Direction.DESC, "createdAt")).limit(25), GuestSession.class);
    }

    List<Payment> listTransfers(String sessionId) {
        GuestSession session = requireSession(sessionId);
        var filter = query(where("sessionId").is(session.getId()).and("method").is(Payment.METHOD_ONLINE)
                .and("restaurantId").is(session.getRestaurantId()).and("branchId").is(session.getBranchId()));
        return mongo.find(filter.with(Sort.by(Sort.Direction.DESC, "createdAt")).limit(25), Payment.class);
    }

    GuestSession requireSession(String id) {
        GuestSession session = sessions.findById(id)
                .orElseThrow(() -> ApiException.notFound("SESSION_NOT_FOUND", "Không tìm thấy phiên."));
        Branch branch = tenants.requireBranch(session.getBranchId());
        if (!branch.getRestaurantId().equals(session.getRestaurantId())) {
            throw ApiException.forbidden("Phiên không thuộc nhà hàng của bạn.");
        }
        return session;
    }

    Payment requireOrderPayment(String id) {
        Payment payment = payments.findById(id).filter(PaymentQueryService::isOrderPayment)
                .orElseThrow(() -> ApiException.notFound("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch bàn."));
        Branch branch = tenants.requireBranch(payment.getBranchId());
        if (!branch.getRestaurantId().equals(payment.getRestaurantId())) {
            throw ApiException.forbidden("Giao dịch không thuộc nhà hàng của bạn.");
        }
        return payment;
    }

    GuestPaymentStatus loadGuestStatus(GuestPrincipal guest, String paymentId) {
        Payment attempt = payments.findById(paymentId).filter(PaymentQueryService::isOrderPayment)
                .filter(payment -> guest.sessionId() != null && guest.sessionId().equals(payment.getSessionId()))
                .orElseThrow(() -> ApiException.notFound("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch."));
        Payment actual = payments.findFirstBySessionIdAndPaymentSuccessTrueOrderByPaidAtDesc(guest.sessionId())
                .orElse(attempt);
        return new GuestPaymentStatus(Boolean.TRUE.equals(actual.getPaymentSuccess()),
                actual.getAmount(), actual.getLastFailure());
    }

    Payment findTransferByCode(String code) {
        return payments.findFirstByOnlineBankingDescription(code).filter(PaymentQueryService::isOrderPayment)
                .orElse(null);
    }

    private static boolean isOrderPayment(Payment payment) {
        return Payment.TYPE_ORDER.equals(payment.getPaymentType());
    }

    private static BranchOption branchOption(Branch branch) {
        return new BranchOption(branch.getId(), Objects.requireNonNullElse(branch.getName(), branch.getId()));
    }
}
