package com.dineaura.plan;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Component;

/**
 * Du an khong bat auto-index-creation, nen chi muc duoc tao tay luc khoi dong.
 * Chi muc duy nhat nay chan hai yeu cau PENDING cua cung mot nha hang khi hai request toi cung luc (BR1-17).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlanIndexes {
    private final MongoTemplate mongo;

    @EventListener(ApplicationReadyEvent.class)
    void ensure() {
        try {
            mongo.indexOps(PlanPurchaseRequest.class).ensureIndex(new Index()
                    .on("restaurantId", Sort.Direction.ASC)
                    .named("uq_one_pending_per_restaurant")
                    .unique()
                    .partial(PartialIndexFilter.of(Criteria.where("status").is(PlanPurchaseRequest.PENDING))));
        } catch (RuntimeException e) {
            // Khong lam hong viec khoi dong; PlanRequestService van kiem tra truoc khi them.
            log.warn("Khong tao duoc chi muc plan_requests: {}", e.getMessage());
        }
    }
}
