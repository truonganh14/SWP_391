package com.dineaura.branch;

import com.dineaura.common.ApiException;
import com.dineaura.common.SubscriptionAccess;
import com.dineaura.restaurant.Restaurant;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class BranchSubscription {
    private final SubscriptionAccess subscriptions;

    Document requireEntitlement(Restaurant restaurant) {
        return subscriptions.requireRight(restaurant, "manage_branch", "branch management");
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

    private static ApiException invalidLimit() {
        return ApiException.conflict("SUBSCRIPTION_INVALID", "The subscription has an invalid branch limit.");
    }
}
