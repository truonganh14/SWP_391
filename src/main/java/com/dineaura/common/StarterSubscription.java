package com.dineaura.common;

import com.dineaura.restaurant.Restaurant;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Component
@RequiredArgsConstructor
public class StarterSubscription {
    public static final String COLLECTION = "subscriptions";
    public static final ObjectId PLAN_ID = new ObjectId("67486cb965a7200c63f47ac8");
    private static final String PLAN_NAME = "DineAura Starter Trial";
    private static final long TRIAL_DAYS = 10;
    public static final String DESCRIPTION = "Dùng thử miễn phí " + TRIAL_DAYS + " ngày kể từ khi kích hoạt.";
    private static final int BRANCH_LIMIT = 5;
    private static final List<String> RIGHTS = List.of("manage_branch", "manage_room", "manage_table");

    private final MongoTemplate mongo;

    public Restaurant activate(Restaurant restaurant) {
        String restaurantId = restaurant.getId();
        var eligible = query(where("id").is(restaurantId).and("ownerId").is(restaurant.getOwnerId()).and("status").is("active")
                .and("subscriptionId").isNull().and("subscriptionExpireTime").isNull()
                .and("subscriptionPurchasedDate").isNull().and("waitForSubscription").isNull()
                .and("subscriptionCheckout").isNull()
                .and("usedTrial").ne(true));
        if (mongo.exists(eligible, Restaurant.class)) {
            Instant now = Instant.now();
            ensurePlan(now);
            // Match eligibility again atomically so a retry or a concurrent purchase cannot extend the trial.
            Restaurant updated = mongo.findAndModify(eligible, Update.update("subscriptionId", PLAN_ID.toHexString())
                            .set("subscriptionPurchasedDate", now).set("subscriptionExpireTime", expiresAt(now))
                            .set("usedTrial", true).currentDate("updatedAt"),
                    FindAndModifyOptions.options().returnNew(true), Restaurant.class);
            if (updated != null) {
                return updated;
            }
        }
        Restaurant current = mongo.findById(restaurantId, Restaurant.class);
        if (current != null && PLAN_ID.toHexString().equals(current.getSubscriptionId())
                && Boolean.TRUE.equals(current.getUsedTrial())) {
            return current;
        }
        throw ApiException.conflict("TRIAL_NOT_AVAILABLE", "The restaurant is not eligible for a trial.");
    }

    private void ensurePlan(Instant now) {
        mongo.upsert(query(where("_id").is(PLAN_ID)), new Update()
                .setOnInsert("name", PLAN_NAME)
                .setOnInsert("description", DESCRIPTION)
                .setOnInsert("order", 0)
                .setOnInsert("allowedRightKeys", RIGHTS)
                .setOnInsert("numberOfBranch", BRANCH_LIMIT)
                .setOnInsert("price", List.of())
                .setOnInsert("createdAt", now)
                .setOnInsert("updatedAt", now), COLLECTION);
    }

    private static Instant expiresAt(Instant start) {
        return start.plus(TRIAL_DAYS, ChronoUnit.DAYS);
    }
}
