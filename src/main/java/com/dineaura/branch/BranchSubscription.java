package com.dineaura.branch;

import com.dineaura.common.ApiException;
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
class BranchSubscription {
    private final MongoTemplate mongo;

    Document requireEntitlement(Restaurant restaurant) {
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
        Document plan = mongo.findOne(filter, Document.class, "subscriptions");
        if (plan == null) {
            throw missing();
        }
        if (!(plan.get("allowedRightKeys") instanceof List<?> rights) || !rights.contains("manage_branch")) {
            throw ApiException.forbidden("The subscription does not allow branch management.");
        }
        return plan;
    }

    void requireAvailableSlot(Document plan, long count) {
        if (!(plan.get("numberOfBranch") instanceof Number quota)) {
            throw invalidLimit();
        }
        double limit = quota.doubleValue();
        if (!Double.isFinite(limit) || limit < 0 || limit != Math.rint(limit)) {
            throw invalidLimit();
        }
        if (count >= limit) {
            throw ApiException.conflict("MAX_BRANCHES_REACHED", "The subscription branch limit has been reached.");
        }
    }

    private static ApiException missing() {
        return ApiException.conflict("SUBSCRIPTION_NOT_FOUND", "The restaurant has no valid subscription plan.");
    }

    private static ApiException invalidLimit() {
        return ApiException.conflict("SUBSCRIPTION_INVALID", "The subscription has an invalid branch limit.");
    }
}
