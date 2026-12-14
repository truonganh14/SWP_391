package com.dineaura.plan;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneOffset;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * WF1 - Kich hoat / gia han goi cho nha hang va ghi lich su (BR1-17, BR1-18, BR1-21).
 * Dung chung cho ADMIN kich hoat thu cong va ADMIN duyet yeu cau cua OWNER.
 */
@Service
@RequiredArgsConstructor
public class PlanActivationService {
    private final MongoTemplate mongo;

    /**
     * Cung goi va con han: cong them vao ngay het han. Khac goi hoac da het han: tinh tu bay gio.
     * Moi lan kich hoat ghi mot dong plan_activations.
     */
    public PlanActivation activate(String restaurantId, String planId, int months,
                                   String adminId, String source, String requestId) {
        if (months < 1 || months > 36) throw ApiException.badRequest("INVALID_MONTHS", "So thang phai tu 1 den 36.");
        Restaurant r = ObjectId.isValid(restaurantId) ? mongo.findById(restaurantId, Restaurant.class) : null;
        if (r == null) throw ApiException.notFound("RESTAURANT_NOT_FOUND", "Khong tim thay nha hang.");
        Plan plan = ObjectId.isValid(planId) ? mongo.findById(planId, Plan.class) : null;
        if (plan == null) throw ApiException.notFound("PLAN_NOT_FOUND", "Khong tim thay goi dich vu.");
        boolean renewing = planId.equals(r.getSubscriptionId());
        if (Boolean.FALSE.equals(plan.getIsActive()) && !renewing) {
            throw ApiException.conflict("PLAN_INACTIVE", "Goi nay da ngung ban.");
        }
        long branches = mongo.count(query(where("restaurantId").is(restaurantId).and("isDeleted").ne(true)), Branch.class);
        if (plan.getNumberOfBranch() != null && branches > plan.getNumberOfBranch()) {
            throw ApiException.conflict("PLAN_BRANCH_LIMIT", "Nha hang dang co " + branches
                    + " chi nhanh, vuot gioi han " + plan.getNumberOfBranch() + " chi nhanh cua goi nay.");
        }
        Instant now = Instant.now();
        Instant current = r.getSubscriptionExpireTime();
        Instant start = renewing && current != null && current.isAfter(now) ? current : now;
        Instant expiry = start.atOffset(ZoneOffset.UTC).plusMonths(months).toInstant();
        mongo.updateFirst(query(where("id").is(restaurantId)), Update.update("subscriptionId", new ObjectId(planId))
                .set("subscriptionPurchasedDate", now)
                .set("subscriptionExpireTime", expiry)
                .unset("waitForSubscription")
                .currentDate("updatedAt"), Restaurant.class);

        PlanActivation log = new PlanActivation();
        log.setRestaurantId(restaurantId);
        log.setRestaurantName(r.getName());
        log.setPlan(PlanSnapshot.of(plan, months));
        log.setActivatedBy(adminId);
        log.setSource(source);
        log.setRequestId(requestId);
        log.setPreviousExpireTime(current);
        log.setNewExpireTime(expiry);
        return mongo.insert(log);
    }
}
