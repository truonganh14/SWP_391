package com.dineaura.common.tenant;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TenantResolverTest {
    private final TenantQueries queries = mock(TenantQueries.class);
    private final TenantResolver resolver = new TenantResolver(queries);
    private final String userId = new ObjectId().toHexString();
    private final String restaurantId = new ObjectId().toHexString();

    @AfterEach
    void clearContext() {
        RequestContextHolder.resetRequestAttributes();
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsAnonymousAndAuthenticatedCallsOutsideAnHttpRequest() {
        assertThatThrownBy(resolver::current).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.getStatus().value()).isEqualTo(401));
        authenticate(Role.OWNER, restaurantId);
        assertDenied();
        verifyNoInteractions(queries);
    }

    @Test
    void rejectsUnownedRestaurantEvenWhenTheUserDocumentPointsToIt() {
        authenticate(Role.OWNER, restaurantId);
        newRequest();
        assertDenied();
    }

    @Test
    void resolvesSingleLegacyOwnershipAndRejectsAmbiguousOwnershipInTheNextRequest() {
        authenticate(Role.OWNER, null);
        newRequest();
        Restaurant owned = new Restaurant();
        owned.setId(restaurantId);
        when(queries.ownedRestaurantCandidates(userId)).thenReturn(List.of(owned));

        TenantContext context = resolver.current();
        assertThat(context.restaurantId()).isEqualTo(restaurantId);
        assertThat(resolver.current()).isSameAs(context);

        newRequest();
        when(queries.ownedRestaurantCandidates(userId)).thenReturn(List.of(owned, new Restaurant()));
        assertDenied();
    }

    @Test
    void managerCannotFallBackToUserBranchIdAfterAssignmentIsRevoked() {
        authenticate(Role.MANAGER, restaurantId);
        newRequest();
        when(queries.restaurantExists(restaurantId)).thenReturn(true);
        when(queries.managedBranches(restaurantId, userId)).thenReturn(List.of());
        assertDenied();
    }

    private void authenticate(Role role, String tenantId) {
        var principal = new AuthUser(userId, "user@example.test", "User", role, tenantId,
                new ObjectId().toHexString());
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    private void newRequest() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    private void assertDenied() {
        assertThatThrownBy(resolver::current).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.getStatus().value()).isEqualTo(403));
    }
}
