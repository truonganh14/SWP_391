package com.dineaura.table;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.common.SubscriptionAccess;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * Shared tenant, role, and branch authorization guard for both Snapshot REST API
 * and WebSocket/STOMP subscription channels (OWNER, MANAGER, STAFF, KDS).
 */
@Component
@RequiredArgsConstructor
public class TableStatusAccess {
    private static final String RIGHT = "manage_table";
    private final TenantService tenants;
    private final SubscriptionAccess subscriptions;
    private final MongoTemplate mongo;

    public Branch requireAccessibleBranch(String branchId) {
        String canonical = new ObjectId(Ids.require(branchId, "branchId")).toHexString();
        TenantContext tenant = tenants.currentContext();
        enforceRoleAndEntitlement(tenant);
        try {
            if (tenant.role() == Role.KDS) {
                tenants.validateKitchenBranchAccess(canonical);
                Branch branch = mongo.findOne(query(where("id").is(canonical)
                        .and("restaurantId").is(tenant.restaurantId())
                        .and("isDeleted").ne(true)), Branch.class);
                if (branch == null) {
                    throw missingBranch();
                }
                return branch;
            }
            return tenants.requireBranch(canonical);
        } catch (ApiException denial) {
            if (denial.getStatus() == HttpStatus.FORBIDDEN) {
                throw missingBranch();
            }
            throw denial;
        }
    }

    public Branch requireAccessibleBranchForUser(AuthUser user, String branchId) {
        if (user == null || user.role() == null) {
            throw ApiException.unauthorized("NOT_LOGGED_IN", "Ban chua dang nhap.");
        }
        String canonical = new ObjectId(Ids.require(branchId, "branchId")).toHexString();
        TenantContext tenant = tenants.resolveContextForUser(user);
        enforceRoleAndEntitlement(tenant);
        try {
            return tenants.requireBranchForUser(user, canonical);
        } catch (ApiException denial) {
            if (denial.getStatus() == HttpStatus.FORBIDDEN) {
                throw missingBranch();
            }
            throw denial;
        }
    }

    private void enforceRoleAndEntitlement(TenantContext tenant) {
        switch (tenant.role()) {
            case OWNER, MANAGER -> {
                var filter = query(where("id").is(tenant.restaurantId()));
                filter.fields().include("subscriptionId", "subscriptionExpireTime");
                Restaurant restaurant = mongo.findOne(filter, Restaurant.class);
                if (restaurant == null) {
                    throw ApiException.notFound("RESTAURANT_NOT_FOUND", "Resource not found in the accessible scope.");
                }
                subscriptions.requireRight(restaurant, RIGHT, "table management");
            }
            case STAFF, KDS -> { }
            default -> throw ApiException.forbidden("The role cannot access realtime table status.");
        }
    }

    private static ApiException missingBranch() {
        return ApiException.notFound("BRANCH_NOT_FOUND", "Branch not found in the accessible scope.");
    }
}
