package com.dineaura.common.tenant;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.BaseDocument;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.room.Room;
import com.dineaura.security.CurrentUser;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import static com.dineaura.common.tenant.TenantResolver.denied;
import static com.dineaura.common.tenant.TenantResolver.objectId;

@Slf4j
@Component
@RequiredArgsConstructor
public class TenantAccessChecker {
    private final TenantResolver resolver;
    private final TenantQueries queries;

    public boolean canAccessResource(String id, TenantResourceType type) {
        try {
            validateResourceAccess(id, type);
            return true;
        } catch (ApiException failure) {
            if (failure.getStatus() == HttpStatus.UNAUTHORIZED || failure.getStatus() == HttpStatus.FORBIDDEN) {
                return false;
            }
            throw failure;
        }
    }

    void validateResourceAccess(String id, TenantResourceType type) {
        if (type == null) {
            throw denied();
        }
        switch (type) {
            case RESTAURANT -> requireRestaurant(id);
            case BRANCH -> requireBranch(id);
            case ROOM -> requireRoom(id);
            case TABLE -> requireTable(id);
            case USER -> validateUserAccess(id);
        }
    }

    Restaurant requireRestaurant(String id) {
        TenantContext tenant = resolver.current();
        String restaurantId = objectId(id);
        if (tenant.scope() != TenantContext.Scope.RESTAURANT || !restaurantId.equals(tenant.restaurantId())) {
            throw denied();
        }
        return requireFound(queries.ownedRestaurant(restaurantId, tenant.userId()));
    }

    Branch requireBranch(String id) {
        return requireScopedBranch(operationalTenant(), id);
    }

    Branch requireBranchForUser(com.dineaura.security.AuthUser user, String id) {
        TenantContext tenant = resolver.resolveForUser(user);
        if (tenant.scope() != TenantContext.Scope.RESTAURANT
                && tenant.scope() != TenantContext.Scope.ASSIGNED_BRANCHES
                && tenant.scope() != TenantContext.Scope.KITCHEN) {
            throw denied();
        }
        return requireScopedBranch(tenant, id);
    }

    Room requireRoom(String id) {
        TenantContext tenant = operationalTenant();
        Room room = requireFound(queries.room(objectId(id), tenant));
        requireScopedBranch(tenant, room.getBranchId());
        return room;
    }

    Table requireTable(String id) {
        TenantContext tenant = operationalTenant();
        Table table = requireFound(queries.table(objectId(id), tenant));
        requireScopedBranch(tenant, table.getBranchId());
        requireRoomLink(table);
        return table;
    }

    void validateKitchenBranchAccess(String id) {
        TenantContext tenant = resolver.current();
        if (tenant.scope() != TenantContext.Scope.KITCHEN) {
            throw denied();
        }
        requireScopedBranch(tenant, id);
    }

    void validateManagerAssignment(String branchId, String managerId) {
        TenantContext tenant = resolver.current();
        if (tenant.role() != Role.OWNER) {
            throw denied();
        }
        requireScopedBranch(tenant, branchId);
        if (!queries.activeManagerExists(objectId(managerId), tenant.restaurantId())) {
            throw denied();
        }
    }

    void validateAdminResourceAccess(String id, TenantResourceType type) {
        TenantContext admin = resolver.current();
        if (admin.scope() != TenantContext.Scope.PLATFORM || type == null) {
            throw denied();
        }
        String resourceId = objectId(id);
        log.info("Platform tenant access requested by adminId={} resourceType={} resourceId={}",
                admin.userId(), type, resourceId);
        BaseDocument resource = requireFound(queries.platformResource(resourceId, type));
        switch (type) {
            case RESTAURANT -> { /* The restaurant is the root. */ }
            case BRANCH -> validateBranchDocument((Branch) resource);
            case ROOM -> {
                Room room = (Room) resource;
                requireBranchLink(room.getRestaurantId(), room.getBranchId());
            }
            case TABLE -> {
                Table table = (Table) resource;
                requireBranchLink(table.getRestaurantId(), table.getBranchId());
                requireRoomLink(table);
            }
            case USER -> validatePlatformUser((User) resource);
        }
        log.info("Platform tenant access granted to adminId={} resourceType={} resourceId={}",
                admin.userId(), type, resourceId);
    }

    private void validateUserAccess(String id) {
        var user = CurrentUser.require();
        String targetId = objectId(id);
        if (targetId.equals(objectId(user.id()))) {
            return;
        }
        TenantContext tenant = resolver.current();
        if (tenant.role() != Role.OWNER && tenant.role() != Role.MANAGER) {
            throw denied();
        }
        User target = requireFound(queries.tenantUser(targetId, tenant));
        // Manager assignments use Branch.managerIds. Staff and KDS require a valid User.branchId.
        if (target.getRole() != Role.MANAGER) {
            requireScopedBranch(tenant, target.getBranchId());
        }
    }

    private TenantContext operationalTenant() {
        TenantContext tenant = resolver.current();
        if (tenant.scope() != TenantContext.Scope.RESTAURANT
                && tenant.scope() != TenantContext.Scope.ASSIGNED_BRANCHES) {
            throw denied();
        }
        return tenant;
    }

    private Branch requireScopedBranch(TenantContext tenant, String id) {
        String branchId = objectId(id);
        if (tenant.scope() != TenantContext.Scope.RESTAURANT && !tenant.branchIds().contains(branchId)) {
            throw denied();
        }
        return requireFound(queries.branch(tenant.restaurantId(), branchId));
    }

    private void validateBranchDocument(Branch branch) {
        if (Boolean.TRUE.equals(branch.getIsDeleted())
                || !queries.restaurantExists(objectId(branch.getRestaurantId()))) {
            throw denied();
        }
    }

    private void requireBranchLink(String restaurantId, String branchId) {
        String tenantId = objectId(restaurantId);
        if (!queries.restaurantExists(tenantId)) {
            throw denied();
        }
        requireFound(queries.branch(tenantId, objectId(branchId)));
    }

    private void requireRoomLink(Table table) {
        if (!queries.roomExists(objectId(table.getRoomId()), objectId(table.getRestaurantId()),
                objectId(table.getBranchId()))) {
            throw denied();
        }
    }

    private void validatePlatformUser(User user) {
        if (user.getBranchId() != null) {
            requireBranchLink(user.getRestaurantId(), user.getBranchId());
        } else if (user.getRestaurantId() != null && !queries.restaurantExists(objectId(user.getRestaurantId()))) {
            throw denied();
        }
    }

    private static <T> T requireFound(T document) {
        if (document == null) {
            throw denied();
        }
        return document;
    }
}
