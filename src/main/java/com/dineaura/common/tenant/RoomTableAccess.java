package com.dineaura.common.tenant;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.common.SubscriptionAccess;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.room.Room;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Component
@RequiredArgsConstructor
public class RoomTableAccess {
    private final TenantService tenants;
    private final SubscriptionAccess subscriptions;
    private final MongoTemplate mongo;

    public TenantContext context(String right) {
        TenantContext tenant = tenants.currentContext();
        switch (tenant.role()) {
            case OWNER, MANAGER -> {
                var filter = query(where("id").is(tenant.restaurantId()));
                filter.fields().include("subscriptionId", "subscriptionExpireTime");
                Restaurant restaurant = mongo.findOne(filter, Restaurant.class);
                if (restaurant == null) {
                    throw missing("RESTAURANT");
                }
                subscriptions.requireRight(restaurant, right, right.equals("manage_room") ? "room management" : "table management");
            }
            case STAFF -> { } // The Express entitlement middleware grants staff their endpoint-specific permissions.
            default -> throw ApiException.forbidden("The role cannot manage rooms or tables.");
        }
        return tenant;
    }

    public Collection<String> branches(String requestedId) {
        return requestedId == null ? tenants.getAccessibleBranchIds() : List.of(branch(requestedId).getId());
    }

    public Branch createBranch(TenantContext tenant, String requestedId) {
        if (requestedId == null && tenant.role() == Role.MANAGER && tenant.branchIds().size() == 1) {
            return branch(tenant.branchIds().iterator().next());
        }
        return branch(requestedId);
    }

    public Branch branch(String id) {
        return require(id, "branchId", "BRANCH", tenants::requireBranch);
    }

    public Room room(String id) {
        return require(id, "roomId", "ROOM", tenants::requireRoom);
    }

    public Table table(String id) {
        return require(id, "tableId", "TABLE", tenants::requireTable);
    }

    private static <T> T require(String id, String field, String resource, Function<String, T> lookup) {
        String canonical = new ObjectId(Ids.require(id, field)).toHexString();
        try {
            return lookup.apply(canonical);
        } catch (ApiException denial) {
            if (denial.getStatus() == HttpStatus.FORBIDDEN) {
                throw missing(resource);
            }
            throw denial;
        }
    }

    public static List<String> canonicalIds(List<String> ids, String field, boolean rejectDuplicates) {
        var unique = new LinkedHashSet<String>();
        for (String id : ids) {
            if (!unique.add(new ObjectId(Ids.require(id, field)).toHexString()) && rejectDuplicates) {
                throw ApiException.badRequest("DUPLICATE_IDS", field + " contains a duplicate ObjectId.");
            }
        }
        return List.copyOf(unique);
    }

    private static ApiException missing(String resource) {
        return ApiException.notFound(resource + "_NOT_FOUND", "Resource not found in the accessible scope.");
    }
}
