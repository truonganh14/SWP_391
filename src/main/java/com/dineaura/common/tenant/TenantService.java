package com.dineaura.common.tenant;

import com.dineaura.branch.Branch;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.room.Room;
import com.dineaura.security.CurrentUser;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.stream.Collectors;

import static com.dineaura.common.tenant.TenantResolver.denied;

@Service
@RequiredArgsConstructor
public class TenantService {
    private final TenantResolver resolver;
    private final TenantAccessChecker access;
    private final TenantQueries queries;

    public TenantContext currentContext() {
        return resolver.current();
    }

    public String getCurrentUserId() {
        return CurrentUser.require().id();
    }

    public Role getCurrentRole() {
        return CurrentUser.require().role();
    }

    public String getCurrentRestaurantId() {
        String restaurantId = currentContext().restaurantId();
        if (restaurantId == null) {
            throw denied();
        }
        return restaurantId;
    }

    /** Branch predicates for the current tenant. Endpoints must still authorize the operation. */
    public Set<String> getAccessibleBranchIds() {
        TenantContext tenant = currentContext();
        return switch (tenant.scope()) {
            case RESTAURANT -> queries.restaurantBranches(tenant.restaurantId()).stream()
                    .map(Branch::getId).collect(Collectors.toUnmodifiableSet());
            case ASSIGNED_BRANCHES, KITCHEN -> tenant.branchIds();
            case PLATFORM -> throw denied();
        };
    }

    public void validateRestaurantAccess(String id) {
        requireRestaurant(id);
    }

    public Restaurant requireRestaurant(String id) {
        return access.requireRestaurant(id);
    }

    public void validateBranchAccess(String id) {
        access.requireBranch(id);
    }

    public void validateResourceAccess(String id, TenantResourceType type) {
        access.validateResourceAccess(id, type);
    }

    public Branch requireBranch(String id) {
        return access.requireBranch(id);
    }

    public Branch requireBranchForUser(com.dineaura.security.AuthUser user, String id) {
        return access.requireBranchForUser(user, id);
    }

    public TenantContext resolveContextForUser(com.dineaura.security.AuthUser user) {
        return resolver.resolveForUser(user);
    }

    public Room requireRoom(String id) {
        return access.requireRoom(id);
    }

    public Table requireTable(String id) {
        return access.requireTable(id);
    }

    public void validateKitchenBranchAccess(String branchId) {
        access.validateKitchenBranchAccess(branchId);
    }

    public void validateManagerAssignment(String branchId, String managerId) {
        access.validateManagerAssignment(branchId, managerId);
    }

    public void validateAdminResourceAccess(String id, TenantResourceType type) {
        access.validateAdminResourceAccess(id, type);
    }
}
