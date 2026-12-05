package com.dineaura.common.tenant;

import com.dineaura.branch.Branch;
import com.dineaura.common.BaseDocument;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.room.Room;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Repository
@RequiredArgsConstructor
class TenantQueries {
    private final MongoTemplate mongo;

    Restaurant ownedRestaurant(String restaurantId, String ownerId) {
        return mongo.findOne(query(where("id").is(restaurantId).and("ownerId").is(ownerId)), Restaurant.class);
    }

    List<Restaurant> ownedRestaurantCandidates(String ownerId) {
        return mongo.find(query(where("ownerId").is(ownerId)).limit(2), Restaurant.class);
    }

    boolean restaurantExists(String restaurantId) {
        return mongo.exists(query(where("id").is(restaurantId)), Restaurant.class);
    }

    List<Branch> restaurantBranches(String restaurantId) {
        Query query = query(branchesIn(restaurantId));
        query.fields().include("id");
        return mongo.find(query, Branch.class);
    }

    List<Branch> managedBranches(String restaurantId, String managerId) {
        Query query = query(branchesIn(restaurantId).and("managerIds").is(managerId));
        query.fields().include("id");
        return mongo.find(query, Branch.class);
    }

    Branch branch(String restaurantId, String branchId) {
        return mongo.findOne(query(branchesIn(restaurantId).and("id").is(branchId)), Branch.class);
    }

    Room room(String id, TenantContext tenant) {
        return mongo.findOne(branchResource(id, tenant), Room.class);
    }

    boolean roomExists(String id, String restaurantId, String branchId) {
        return mongo.exists(query(inRestaurant(id, restaurantId).and("branchId").is(branchId)), Room.class);
    }

    Table table(String id, TenantContext tenant) {
        return mongo.findOne(branchResource(id, tenant), Table.class);
    }

    User tenantUser(String id, TenantContext tenant) {
        Criteria criteria = inRestaurant(id, tenant.restaurantId());
        if (tenant.role() == Role.MANAGER) {
            criteria.and("role").in(Role.STAFF, Role.KDS).and("branchId").in(tenant.branchIds());
        } else {
            criteria.and("role").in(Role.MANAGER, Role.STAFF, Role.KDS);
        }
        return mongo.findOne(query(criteria), User.class);
    }

    boolean activeManagerExists(String id, String restaurantId) {
        return mongo.exists(query(inRestaurant(id, restaurantId).and("role").is(Role.MANAGER)
                .and("status").regex("^active$", "i")), User.class);
    }

    /** Caller must authorize and audit the platform operation before using this lookup. */
    BaseDocument platformResource(String id, TenantResourceType type) {
        return switch (type) {
            case RESTAURANT -> mongo.findById(id, Restaurant.class);
            case BRANCH -> mongo.findById(id, Branch.class);
            case ROOM -> mongo.findById(id, Room.class);
            case TABLE -> mongo.findById(id, Table.class);
            case USER -> mongo.findById(id, User.class);
        };
    }

    private static Criteria branchesIn(String restaurantId) {
        return where("restaurantId").is(restaurantId).and("isDeleted").ne(true);
    }

    private static Criteria inRestaurant(String id, String restaurantId) {
        return where("id").is(id).and("restaurantId").is(restaurantId);
    }

    private static Query branchResource(String id, TenantContext tenant) {
        Criteria criteria = inRestaurant(id, tenant.restaurantId());
        if (tenant.scope() == TenantContext.Scope.ASSIGNED_BRANCHES) {
            criteria.and("branchId").in(tenant.branchIds());
        }
        return query(criteria);
    }
}
