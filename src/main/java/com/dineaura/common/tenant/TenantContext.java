package com.dineaura.common.tenant;

import com.dineaura.user.Role;

import java.util.Set;

/** Server-resolved authorization snapshot, scoped to the current request. */
public record TenantContext(String userId, Role role, Scope scope, String restaurantId, Set<String> branchIds) {
    public TenantContext {
        branchIds = Set.copyOf(branchIds);
    }

    public enum Scope {
        PLATFORM, RESTAURANT, ASSIGNED_BRANCHES, KITCHEN
    }
}
