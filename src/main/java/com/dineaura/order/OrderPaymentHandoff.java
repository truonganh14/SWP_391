package com.dineaura.order;

import com.dineaura.payment.Payment;
import com.dineaura.payment.PaymentSucceeded;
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
class OrderPaymentHandoff {
    private final MongoTemplate mongo;

    @Order(0)
    @EventListener
    void markOrdersPaid(PaymentSucceeded event) {
        if (Payment.TYPE_ORDER.equals(event.paymentType())) {
            mongo.updateMulti(query(where("id").in(event.invoice().orderIds())
                    .and("guestSessionId").is(event.sessionId())), new Update().set("isPaid", true),
                    com.dineaura.order.Order.class);
        }
    }
}
