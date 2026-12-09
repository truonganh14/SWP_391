package com.dineaura.common.tenant;

import com.dineaura.common.ApiException;
import com.dineaura.security.AuthUser;
import com.dineaura.security.CurrentUser;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class TenantResolver {
    private static final String ATTRIBUTE = TenantResolver.class.getName() + ".context";
    private final TenantQueries queries;

    TenantContext current() {
        AuthUser user = CurrentUser.require();
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request == null) {
            throw denied();
        }
        if (request.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) instanceof TenantContext context
                && context.userId().equals(user.id()) && context.role() == user.role()) {
            return context;
        }
        TenantContext context = resolve(user);
        request.setAttribute(ATTRIBUTE, context, RequestAttributes.SCOPE_REQUEST);
        return context;
    }

    TenantContext resolveForUser(AuthUser user) {
        if (user == null) {
            throw denied();
        }
        return resolve(user);
    }

    private TenantContext resolve(AuthUser user) {
        String userId = objectId(user.id());
        if (user.role() == null) {
            throw denied();
        }
        return switch (user.role()) {
            case ADMIN -> new TenantContext(userId, user.role(), TenantContext.Scope.PLATFORM, null, Set.of());
            case OWNER -> ownerContext(user, userId);
            case MANAGER, STAFF, KDS -> branchContext(user, userId);
        };
    }

    private TenantContext ownerContext(AuthUser user, String userId) {
        String restaurantId = user.restaurantId();
        if (restaurantId == null || restaurantId.isBlank()) {
            var restaurants = queries.ownedRestaurantCandidates(userId);
            if (restaurants.size() != 1) {
                throw denied();
            }
            restaurantId = objectId(restaurants.get(0).getId());
        } else {
            restaurantId = objectId(restaurantId);
            if (queries.ownedRestaurant(restaurantId, userId) == null) {
                throw denied();
            }
        }
        return new TenantContext(userId, user.role(), TenantContext.Scope.RESTAURANT, restaurantId, Set.of());
    }

    private TenantContext branchContext(AuthUser user, String userId) {
        String restaurantId = objectId(user.restaurantId());
        if (!queries.restaurantExists(restaurantId)) {
            throw denied();
        }
        if (user.is(Role.MANAGER)) {
            var branchIds = queries.managedBranches(restaurantId, userId).stream()
                    .map(branch -> objectId(branch.getId())).collect(Collectors.toUnmodifiableSet());
            if (branchIds.isEmpty()) {
                throw denied();
            }
            return new TenantContext(userId, user.role(), TenantContext.Scope.ASSIGNED_BRANCHES, restaurantId, branchIds);
        }
        String branchId = objectId(user.branchId());
        if (queries.branch(restaurantId, branchId) == null) {
            throw denied();
        }
        var scope = user.is(Role.KDS) ? TenantContext.Scope.KITCHEN
                : TenantContext.Scope.ASSIGNED_BRANCHES;
        return new TenantContext(userId, user.role(), scope, restaurantId, Set.of(branchId));
    }

    static String objectId(String id) {
        if (id == null || !ObjectId.isValid(id)) {
            throw denied();
        }
        return new ObjectId(id).toHexString();
    }

    static ApiException denied() {
        return ApiException.forbidden("Ban khong co quyen truy cap tai nguyen nay.");
    }
}
