package com.dineaura.payment;

import com.dineaura.common.ApiException;
import com.dineaura.customer.CustomerBillService;
import com.dineaura.customer.GuestPrincipal;
import com.dineaura.customer.GuestSession;
import com.dineaura.customer.GuestSessionRepository;
import com.dineaura.customer.PublicBankAccount;
import com.dineaura.customer.SessionMutationLock;
import com.dineaura.order.OrderItemStatus;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.common.BankAccount;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentLifecycleService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> READY = Set.of(OrderItemStatus.READY, OrderItemStatus.SERVED);
    private final PaymentRepository payments;
    private final GuestSessionRepository sessions;
    private final CustomerBillService bills;
    private final PaymentBankService banks;
    private final MongoTemplate mongo;
    private final ApplicationEventPublisher events;
    private final RealtimeNotifier realtime;

    public record Checkout(Payment payment, PublicBankAccount bankAccount, String qrUrl) {}

    @SuppressWarnings("unchecked")
    public Invoice invoice(GuestSession session) {
        Map<String, Object> bill = bills.currentBill(new GuestPrincipal(null, null, session.getId(), false));
        Map<String, Object> table = (Map<String, Object>) bill.get("table");
        List<Map<String, Object>> lines = new ArrayList<>((List<Map<String, Object>>) bill.get("confirmedItems"));
        lines.addAll((List<Map<String, Object>>) bill.get("pendingItems"));
        boolean payable = lines.stream().allMatch(line -> READY.contains(Objects.toString(line.get("status"), "")));
        return new Invoice(session.getTableId(), (String) table.get("name"),
                ((List<String>) bill.get("orderIds")).stream().sorted().toList(),
                lines.stream().map(l -> new Invoice.Line((String) l.get("orderItemId"),
                        (String) l.get("menuItemId"), (String) l.get("name"), number(l,"quantity").intValue(),
                        number(l,"lineSubtotal").doubleValue(), number(l,"lineTax").doubleValue(),
                        number(l,"lineTotal").doubleValue())).sorted(Comparator.comparing(Invoice.Line::orderItemId)).toList(),
                number(bill,"subtotal").doubleValue(), number(bill,"taxAmount").doubleValue(),
                Math.round(number(bill,"total").doubleValue()), payable);
    }

    public Checkout orderCheckout(GuestSession session) {
        return SessionMutationLock.within(session.getId(), () -> createOrderCheckout(session));
    }

    private Checkout createOrderCheckout(GuestSession session) {
        if (paidForSession(session.getId()) != null) throw sessionAlreadyPaid();
        Invoice invoice = invoice(session);
        requirePayable(invoice);

        Payment payment = forSession(session);
        payment.setMethod(Payment.METHOD_ONLINE);
        payment.setAmount((double) invoice.total());
        payment.setInvoice(invoice);
        BankAccount account = banks.receivingAccount(payment);
        Payment previous = mongo.findOne(query(where("sessionId").is(session.getId()).and("method").is("online")
                .and("paymentSuccess").is(false).and("invoice").is(invoice)
                .and("receivingAccount.bankPin").is(account.getBankPin())
                .and("receivingAccount.accountNumber").is(account.getAccountNumber())), Payment.class);
        if (previous == null) {
            payment.setReceivingAccount(account);
            payment.setOnlineBankingDescription(transferCode());
            previous = payments.insert(payment);
        }
        account = previous.getReceivingAccount();
        return new Checkout(previous, PublicBankAccount.of(account), banks.qr(previous, account));
    }

    public Payment payCash(GuestSession session, String staffId, long received, long expectedTotal) {
        return SessionMutationLock.within(session.getId(),
                () -> settleCash(session, staffId, received, expectedTotal));
    }

    private Payment settleCash(GuestSession session, String staffId, long received, long expectedTotal) {
        Payment existing = paidForSession(session.getId());
        if (existing != null) return validateCashRetry(existing, staffId, received, expectedTotal);
        Invoice invoice = invoice(session);
        requirePayable(invoice);
        if (expectedTotal != invoice.total()) throw changed();
        if (received < invoice.total()) {
            throw ApiException.badRequest("INSUFFICIENT_CASH", "Tiền khách đưa thấp hơn tổng hóa đơn.");
        }
        Payment payment = forSession(session);
        payment.setMethod(Payment.METHOD_CASH);
        payment.setAmount((double) invoice.total());
        payment.setInvoice(invoice);
        payment.setStaffId(staffId);
        payment.setCashReceived(received);
        payment.setChange(received - invoice.total());
        payment.setConfirmation("cash");
        setPaid(payment);
        payments.ensureIndexes();
        try {
            return retryHandoff(payments.insert(payment));
        } catch (DuplicateKeyException e) {
            Payment winner = paidForSession(session.getId());
            if (winner != null) return validateCashRetry(winner, staffId, received, expectedTotal);
            throw e;
        }
    }

    private Payment validateCashRetry(Payment paid, String staffId, long received, long expectedTotal) {
        if (!Payment.METHOD_CASH.equals(paid.getMethod()) || !Objects.equals(paid.getStaffId(), staffId)
                || !Objects.equals(paid.getCashReceived(), received)
                || paid.getAmount() == null || paid.getAmount() != expectedTotal) {
            throw sessionAlreadyPaid();
        }
        return retryHandoff(paid);
    }

    Payment confirm(Payment payment, long amount, String staffId, String bankReference, String gatewayId) {
        if (!Payment.TYPE_ORDER.equals(payment.getPaymentType()) || payment.getSessionId() == null) {
            throw ApiException.badRequest("NOT_ORDER_PAYMENT", "Chỉ xác nhận thanh toán bàn.");
        }
        return SessionMutationLock.within(payment.getSessionId(), () -> settleTransfer(payments.findById(payment.getId())
                .orElseThrow(PaymentLifecycleService::changed), amount, staffId, bankReference, gatewayId));
    }

    private Payment settleTransfer(Payment payment, long amount, String staffId, String bankReference,
                                   String gatewayId) {
        if (!Payment.METHOD_ONLINE.equals(payment.getMethod())) {
            throw ApiException.badRequest("NOT_ONLINE_PAYMENT", "Chỉ xác nhận giao dịch chuyển khoản.");
        }
        BankAccount account = account(payment);
        String accountKey = account.getBankPin().toUpperCase(Locale.ROOT) + ":" + account.getAccountNumber() + ":";
        String key = accountKey + bankReference.strip().toUpperCase(Locale.ROOT);
        boolean casso = gatewayId != null;
        if (payment.getAmount() == null || Math.round(payment.getAmount()) != amount) {
            if (!Boolean.TRUE.equals(payment.getPaymentSuccess())) failed(payment, "AMOUNT_MISMATCH");
            throw ApiException.conflict("AMOUNT_MISMATCH", "Tiền chuyển khoản không khớp yêu cầu.");
        }
        if (Boolean.TRUE.equals(payment.getPaymentSuccess())) {
            if (payment.getTransactionKey() != null && !key.equals(payment.getTransactionKey())) {
                throw ApiException.conflict("PAYMENT_ALREADY_SETTLED", "Yêu cầu này đã khớp giao dịch khác.");
            }
            if (casso && payment.getGatewayKey() != null && !payment.getGatewayKey().equals(accountKey + gatewayId)) {
                throw ApiException.conflict("PAYMENT_ALREADY_SETTLED", "Yêu cầu này đã khớp giao dịch Casso khác.");
            }
            return retryHandoff(payment);
        }
        if (paidForSession(payment.getSessionId()) != null) {
            throw sessionAlreadyPaid();
        }

        GuestSession session = sessions.findById(payment.getSessionId()).filter(GuestSession::open)
                .orElseThrow(PaymentLifecycleService::changed);
        Invoice invoice = invoice(session);
        requirePayable(invoice);
        if (invoice.total() != amount
                || (payment.getInvoice() != null && !payment.getInvoice().sameBill(invoice))) {
            failed(payment, "BILL_CHANGED");
            throw changed();
        }
        setPaid(payment);
        Update update = new Update().set("paymentSuccess", true).set("paidAt", payment.getPaidAt())
                .set("updatedAt", payment.getPaidAt()).set("invoice", invoice)
                .set("handoffPending", true).set("settlementKey", payment.getSettlementKey())
                .set("transactionKey", key).set("confirmation", casso ? "casso" : "manual")
                .unset("lastFailure");
        if (casso) update.set("gatewayKey", accountKey + gatewayId);
        if (staffId != null) update.set("staffId", staffId);
        payments.ensureIndexes();
        Payment saved;
        try {
            saved = mongo.findAndModify(query(where("id").is(payment.getId()).and("paymentSuccess").ne(true)),
                    update, FindAndModifyOptions.options().returnNew(true), Payment.class);
        } catch (DuplicateKeyException e) {
            saved = payments.findById(payment.getId()).filter(p -> key.equals(p.getTransactionKey()))
                    .orElseThrow(() -> ApiException.conflict("PAYMENT_DUPLICATE", "Phiên hoặc giao dịch đã đối soát."));
        }
        if (saved == null) {
            saved = payments.findById(payment.getId()).filter(p -> Boolean.TRUE.equals(p.getPaymentSuccess()))
                    .orElseThrow(PaymentLifecycleService::changed);
        }
        return retryHandoff(saved);
    }

    Payment paidForSession(String sessionId) {
        return payments.findFirstBySessionIdAndPaymentSuccessTrueOrderByPaidAtDesc(sessionId).orElse(null);
    }

    BankAccount account(Payment payment) {
        return payment.getReceivingAccount() == null ? banks.receivingAccount(payment) : payment.getReceivingAccount();
    }

    private void setPaid(Payment payment) {
        payment.setPaymentSuccess(true);
        payment.setPaidAt(Instant.now());
        payment.setHandoffPending(true);
        payment.setSettlementKey("order:" + payment.getSessionId());
    }

    private Payment retryHandoff(Payment payment) {
        if (!Boolean.TRUE.equals(payment.getHandoffPending())) return payment;
        try {
            events.publishEvent(new PaymentSucceeded(payment.getId(), payment.getPaymentType(),
                    payment.getRestaurantId(), payment.getBranchId(), payment.getSessionId(),
                    payment.getAmount().longValue(), payment.getPaidAt(),
                    payment.getInvoice()));
            notifyOrder(payment, true, "Thanh toán thành công.");
            mongo.updateFirst(query(where("id").is(payment.getId())),
                    new Update().unset("handoffPending"), Payment.class);
        } catch (RuntimeException e) {
            log.warn("Payment handoff pending for {}", payment.getId(), e);
        }
        return payment;
    }

    @Scheduled(fixedDelay = 30000)
    void retryHandoffs() {
        payments.findTop50ByPaymentTypeAndHandoffPendingTrueOrderByPaidAtAsc(Payment.TYPE_ORDER).forEach(this::retryHandoff);
    }

    private void failed(Payment payment, String reason) {
        mongo.updateFirst(query(where("id").is(payment.getId()).and("paymentSuccess").ne(true)),
                new Update().set("lastFailure", reason), Payment.class);
        notifyOrder(payment, false, reason);
    }

    private void notifyOrder(Payment payment, boolean success, String message) {
        // Ban hien tai cua phien; hoa don tao truoc khi chuyen ban con ghi ban cu (BR3-36).
        String tableId = sessions.findById(payment.getSessionId()).map(GuestSession::getTableId)
                .orElseGet(() -> payment.getInvoice() == null ? "" : payment.getInvoice().tableId());
        realtime.emit(SocketEvents.ORDER_PAID, Map.of("sessionId", payment.getSessionId(), "tableId", tableId,
                        "isSuccess", success, "amount", payment.getAmount(), "message", message),
                SocketRooms.session(payment.getSessionId()), SocketRooms.branchRole(Role.STAFF, payment.getBranchId()),
                SocketRooms.branchRole(Role.MANAGER, payment.getBranchId()),
                SocketRooms.branchRole(Role.KDS, payment.getBranchId()),
                SocketRooms.restaurantRole(Role.OWNER, payment.getRestaurantId()));
    }

    private static Payment forSession(GuestSession session) {
        Payment payment = new Payment();
        payment.setRestaurantId(session.getRestaurantId());
        payment.setBranchId(session.getBranchId());
        payment.setSessionId(session.getId());
        return payment;
    }

    static String transferCode() {
        byte[] bytes = new byte[5];
        RANDOM.nextBytes(bytes);
        return "DA" + HexFormat.of().withUpperCase().formatHex(bytes);
    }

    private static Number number(Map<String, Object> row, String key) {
        return (Number) Objects.requireNonNullElse(row.get(key), 0);
    }

    private static void checkAmount(long amount) {
        if (amount <= 0 || amount > 999_999_999_999L) {
            throw ApiException.badRequest("INVALID_AMOUNT", "Số tiền thanh toán không hợp lệ.");
        }
    }

    private static void requirePayable(Invoice invoice) {
        checkAmount(invoice.total());
        if (!invoice.payable()) {
            throw ApiException.conflict("BILL_NOT_READY", "Cần hoàn tất các món trước khi thanh toán.");
        }
    }

    private static ApiException changed() {
        return ApiException.conflict("BILL_CHANGED", "Hóa đơn đã thay đổi. Hãy tải lại và đối soát với nhân viên.");
    }

    private static ApiException sessionAlreadyPaid() {
        return ApiException.conflict("SESSION_ALREADY_PAID", "Phiên đã có giao dịch thành công.");
    }
}
