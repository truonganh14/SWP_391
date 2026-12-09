package com.dineaura.common;

import com.dineaura.restaurant.Restaurant;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Component
@RequiredArgsConstructor
public class SubscriptionAccess {
    private final MongoTemplate mongo;
    private final StarterSubscription starter;

    public Document requireRight(Restaurant restaurant, String right, String operation) {
        if (restaurant.getSubscriptionId() == null) {
            restaurant = starter.activateIfEligible(restaurant);
        }
        String id = restaurant.getSubscriptionId();
        if (id == null || !ObjectId.isValid(id)) {
            throw missing();
        }
        Instant expiry = restaurant.getSubscriptionExpireTime();
        if (expiry == null) {
            throw ApiException.conflict("SUBSCRIPTION_INVALID", "The subscription has no expiration date.");
        }
        if (!expiry.isAfter(Instant.now())) {
            throw ApiException.conflict("SUBSCRIPTION_EXPIRED", "The subscription has expired.");
        }
        var filter = query(where("_id").is(new ObjectId(id)));
        filter.fields().include("allowedRightKeys", "numberOfBranch");
        Document plan = mongo.findOne(filter, Document.class, StarterSubscription.COLLECTION);
        if (plan == null) {
            throw missing();
        }
        if (!(plan.get("allowedRightKeys") instanceof List<?> rights) || !rights.contains(right)) {
            throw ApiException.forbidden("The subscription does not allow " + operation + ".");
        }
        return plan;
    }

    private static ApiException missing() {
        return ApiException.conflict("SUBSCRIPTION_NOT_FOUND", "The restaurant has no valid subscription plan.");
    }
}
