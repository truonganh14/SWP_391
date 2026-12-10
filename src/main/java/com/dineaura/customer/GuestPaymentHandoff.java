package com.dineaura.customer;

import com.dineaura.order.OrderRepository;
import com.dineaura.payment.Payment;
import com.dineaura.payment.PaymentSucceeded;
import com.dineaura.table.Table;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Component
@RequiredArgsConstructor
class GuestPaymentHandoff {
    private final OrderRepository orders;
    private final GuestSessionRepository sessions;
    private final MongoTemplate mongo;

    @Order(1)
    @EventListener
    void closeSession(PaymentSucceeded event) {
        if (!Payment.TYPE_ORDER.equals(event.paymentType())
                || !orders.findByGuestSessionIdAndIsPaidFalse(event.sessionId()).isEmpty()) return;
        String tableId = event.invoice().tableId();
        mongo.updateFirst(query(where("id").is(event.sessionId()).and("endedAt").is(null)),
                new Update().set("endedAt", event.paidAt()), GuestSession.class);
        if (sessions.findFirstByTableIdAndEndedAtIsNullOrderByCreatedAtDesc(tableId).isEmpty()) {
            mongo.updateFirst(query(where("id").is(tableId).and("branchId").is(event.branchId())),
                    new Update().set("isAvailable", true), Table.class);
        }
    }
}
