package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.*;

class PaymentAccessTest {
    @Test
    void scopesOwnerToTenantAndStaffToAssignedBranch() {
        BranchRepository branches = mock(BranchRepository.class);
        RestaurantRepository restaurants = mock(RestaurantRepository.class);
        Restaurant tenant = new Restaurant();
        tenant.setId("tenant");
        when(restaurants.findById("tenant")).thenReturn(Optional.of(tenant));
        Branch foreign = new Branch();
        foreign.setRestaurantId("foreign");
        Branch assigned = new Branch();
        assigned.setRestaurantId("tenant");
        when(branches.findById("foreign-branch")).thenReturn(Optional.of(foreign));
        when(branches.findById("assigned")).thenReturn(Optional.of(assigned));
        PaymentAccess access = new PaymentAccess(branches, restaurants);

        AuthUser owner = new AuthUser("owner", "", "", Role.OWNER, "tenant", null);
        AuthUser staff = new AuthUser("staff", "", "", Role.STAFF, "tenant", "assigned");
        assertThat(access.branch(staff, "assigned")).isSameAs(assigned);
        assertThatExceptionOfType(ApiException.class).isThrownBy(() -> access.branch(staff, "different"))
                .extracting(ApiException::getErrorCode).isEqualTo("FORBIDDEN");
        assertThatExceptionOfType(ApiException.class).isThrownBy(() -> access.branch(owner, "foreign-branch"))
                .extracting(ApiException::getErrorCode).isEqualTo("BRANCH_NOT_FOUND");
    }
}
