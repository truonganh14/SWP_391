package com.dineaura.customer;

import com.dineaura.branch.BranchMutationLock;
import com.dineaura.order.OrderRepository;
import com.dineaura.payment.Payment;
import com.dineaura.payment.PaymentSucceeded;
import com.dineaura.table.Table;
import com.dineaura.table.TableStatusService;
import com.dineaura.table.TableStatusTrigger;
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
    private final BranchMutationLock mutations;
    private final TableStatusService tableStatus;

    @Order(1)
    @EventListener
    void closeSession(PaymentSucceeded event) {
        if (!Payment.TYPE_ORDER.equals(event.paymentType())
                || !orders.findByGuestSessionIdAndIsPaidFalse(event.sessionId()).isEmpty()) return;
        try (var lease = mutations.acquire(event.restaurantId())) {
            String tableId = event.invoice().tableId();
            var scope = query(where("id").is(tableId).and("branchId").is(event.branchId())
                    .and("restaurantId").is(event.restaurantId()));
            Table table = mongo.findOne(scope, Table.class);
            if (table == null) return;
            var previous = tableStatus.captureSingleTableStatus(table);
            lease.checkpoint();
            long closed = mongo.updateFirst(query(where("id").is(event.sessionId()).and("endedAt").is(null)),
                    new Update().set("endedAt", event.paidAt()).currentDate("updatedAt"), GuestSession.class)
                    .getModifiedCount();
            if (sessions.findFirstByTableIdAndEndedAtIsNullOrderByCreatedAtDesc(tableId).isPresent()) return;
            if (!Boolean.TRUE.equals(table.getIsAvailable())) {
                lease.checkpoint();
                mongo.updateFirst(scope, new Update().set("isAvailable", true).currentDate("updatedAt"), Table.class);
                table.setIsAvailable(true);
                closed = 1;
            }
            if (closed > 0) tableStatus.publishTableChanged(table, previous, TableStatusTrigger.PAYMENT_SUCCEEDED);
        }
    }
}
