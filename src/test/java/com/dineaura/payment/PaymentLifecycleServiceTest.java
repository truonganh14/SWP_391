package com.dineaura.payment;

import com.dineaura.common.ApiException;
import com.dineaura.customer.CustomerBillService;
import com.dineaura.customer.GuestSession;
import com.dineaura.customer.GuestSessionRepository;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.common.BankAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PaymentLifecycleServiceTest {
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final GuestSessionRepository sessions = mock(GuestSessionRepository.class);
    private final CustomerBillService bills = mock(CustomerBillService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final RealtimeNotifier realtime = mock(RealtimeNotifier.class);
    private final PaymentLifecycleService service = new PaymentLifecycleService(payments, sessions, bills,
            mock(PaymentBankService.class), mongo, events, realtime);
    private final GuestSession session = new GuestSession();

    @BeforeEach
    void setup() {
        session.setId("session");
        session.setTableId("table");
        session.setRestaurantId("restaurant");
        session.setBranchId("branch");
        when(bills.currentBill(any())).thenReturn(bill("served"));
        when(payments.insert(any(Payment.class))).thenAnswer(call -> {
            Payment saved = call.getArgument(0);
            saved.setId("payment");
            return saved;
        });
    }

    @Test
    void calculatesChangeAndPublishesThePaidOrderHandoff() {
        Payment paid = service.payCash(session, "staff", 120_000, 99_000);
        assertThat(paid.getChange()).isEqualTo(21_000L);
        assertThat(paid.getInvoice().orderIds()).containsExactly("order");
        assertThat(paid.getSettlementKey()).isEqualTo("order:session");
        verify(events).publishEvent(any(PaymentSucceeded.class));
        verify(realtime).emit(eq("order:paid"), argThat(payload -> payload instanceof Map<?, ?> data
                        && Boolean.TRUE.equals(data.get("isSuccess")) && "session".equals(data.get("sessionId"))),
                eq("session:session"), eq("branch:STAFF:branch"), eq("branch:MANAGER:branch"),
                eq("branch:KDS:branch"), eq("restaurant:OWNER:restaurant"));
    }

    @Test
    void rejectsInsufficientCashAndStaleTotals() {
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> service.payCash(session, "staff", 90_000, 99_000))
                .extracting(ApiException::getErrorCode).isEqualTo("INSUFFICIENT_CASH");
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> service.payCash(session, "staff", 120_000, 98_000))
                .extracting(ApiException::getErrorCode).isEqualTo("BILL_CHANGED");
        verify(payments, never()).insert(any(Payment.class));
    }

    @Test
    void keepsAnExistingSettlementOnRetry() {
        Payment previous = new Payment();
        previous.setPaymentSuccess(true);
        previous.setMethod(Payment.METHOD_CASH);
        previous.setStaffId("staff");
        previous.setAmount(99_000d);
        previous.setCashReceived(120_000L);
        when(payments.findFirstBySessionIdAndPaymentSuccessTrueOrderByPaidAtDesc("session"))
                .thenReturn(Optional.of(previous));

        assertThat(service.payCash(session, "staff", 120_000, 99_000)).isSameAs(previous);
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> service.payCash(session, "staff", 130_000, 99_000))
                .extracting(ApiException::getErrorCode).isEqualTo("SESSION_ALREADY_PAID");
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> service.orderCheckout(session))
                .extracting(ApiException::getErrorCode).isEqualTo("SESSION_ALREADY_PAID");
        verifyNoInteractions(bills, events);
    }

    @Test
    void generatesTransferCodeWithTheExpectedFormat() {
        assertThat(PaymentLifecycleService.transferCode()).matches("DA[0-9A-F]{10}");
    }

    @Test
    void rejectsCheckoutWhileFoodIsCooking() {
        when(bills.currentBill(any())).thenReturn(bill("cooking"));
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> service.payCash(session, "staff", 120_000, 99_000))
                .extracting(ApiException::getErrorCode).isEqualTo("BILL_NOT_READY");
        verify(payments, never()).insert(any(Payment.class));
    }

    @Test
    void staffConfirmsTransferWithoutCassoAndStoresTheBankReference() {
        Payment transfer = new Payment();
        transfer.setId("payment");
        transfer.setSessionId(session.getId());
        transfer.setBranchId(session.getBranchId());
        transfer.setRestaurantId(session.getRestaurantId());
        transfer.setMethod(Payment.METHOD_ONLINE);
        transfer.setAmount(99_000d);
        BankAccount account = new BankAccount();
        account.setBankPin("970436");
        account.setAccountNumber("123456");
        transfer.setReceivingAccount(account);
        when(payments.findById("payment")).thenReturn(Optional.of(transfer));
        when(sessions.findById("session")).thenReturn(Optional.of(session));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(Payment.class))).thenAnswer(call -> {
                    Update update = call.getArgument(1);
                    var fields = update.getUpdateObject().get("$set", org.bson.Document.class);
                    assertThat(fields).containsEntry("staffId", "staff")
                            .containsEntry("confirmation", "manual")
                            .containsEntry("transactionKey", "970436:123456:REF1");
                    transfer.setInvoice((Invoice) fields.get("invoice"));
                    transfer.setTransactionKey(fields.getString("transactionKey"));
                    return transfer;
                });

        assertThat(service.confirm(transfer, 99_000, "staff", "ref1", null).getPaymentSuccess()).isTrue();
        assertThat(service.confirm(transfer, 99_000, "staff", "REF1", null)).isSameAs(transfer);
        verify(mongo, times(1)).findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Payment.class));
    }

    /** BR3-36: QR tao o ban cu van thu duoc sau khi chuyen ban, hoa don luu ban moi. */
    @Test
    void transferRequestedBeforeMovingTableIsStillAccepted() {
        BankAccount account = new BankAccount();
        account.setBankPin("970436");
        account.setAccountNumber("123456");
        Payment transfer = new Payment();
        transfer.setId("payment");
        transfer.setSessionId("session");
        transfer.setBranchId("branch");
        transfer.setRestaurantId("restaurant");
        transfer.setMethod(Payment.METHOD_ONLINE);
        transfer.setAmount(99_000d);
        transfer.setReceivingAccount(account);
        transfer.setInvoice(service.invoice(session));
        session.setTableId("new-table");
        when(payments.findById("payment")).thenReturn(Optional.of(transfer));
        when(sessions.findById("session")).thenReturn(Optional.of(session));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(Payment.class))).thenAnswer(call -> {
                    Update update = call.getArgument(1);
                    transfer.setInvoice((Invoice) update.getUpdateObject()
                            .get("$set", org.bson.Document.class).get("invoice"));
                    return transfer;
                });

        assertThat(service.confirm(transfer, 99_000, "staff", "ref1", null).getInvoice().tableId())
                .isEqualTo("new-table");

        Invoice requested = transfer.getInvoice();
        when(bills.currentBill(any())).thenReturn(bill("cooking"));
        assertThat(requested.sameBill(service.invoice(session))).isFalse();
    }

    @Test
    void rejectsDifferentTransferAmountAndStoresFailure() {
        Payment payment = new Payment();
        payment.setId("payment");
        payment.setSessionId("session");
        payment.setBranchId("branch");
        payment.setRestaurantId("restaurant");
        payment.setMethod(Payment.METHOD_ONLINE);
        payment.setAmount(99_000d);
        BankAccount account = new BankAccount();
        account.setBankPin("970436");
        account.setAccountNumber("123456");
        payment.setReceivingAccount(account);
        when(payments.findById("payment")).thenReturn(Optional.of(payment));

        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> service.confirm(payment, 100_000, null, "transfer", "1"))
                .extracting(ApiException::getErrorCode).isEqualTo("AMOUNT_MISMATCH");
        var update = org.mockito.ArgumentCaptor.forClass(Update.class);
        verify(mongo).updateFirst(any(Query.class), update.capture(), eq(Payment.class));
        assertThat(update.getValue().getUpdateObject().get("$set", org.bson.Document.class))
                .containsEntry("lastFailure", "AMOUNT_MISMATCH");
        assertThat(payment.getPaymentSuccess()).isFalse();
    }

    private Map<String, Object> bill(String status) {
        return Map.of("table", Map.of("name", "Bàn 1"), "orderIds", List.of("order"),
                "confirmedItems", List.of(Map.of("orderItemId", "item", "menuItemId", "menu", "name", "Món",
                        "quantity", 1, "lineSubtotal", 90_000d, "lineTax", 9_000d, "lineTotal", 99_000d,
                        "status", status)), "pendingItems", List.of(), "subtotal", 90_000d,
                "taxAmount", 9_000d, "total", 99_000d);
    }
}
