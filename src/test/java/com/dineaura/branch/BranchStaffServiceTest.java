package com.dineaura.branch;

import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.dineaura.user.UserService;
import com.mongodb.client.result.UpdateResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BranchStaffServiceTest {
    private static final String RESTAURANT_ID = "6748762d9758a962e4dfbd80";
    private static final String BRANCH_A = "6748762d9758a962e4dfbd81";
    private static final String BRANCH_B = "6748762d9758a962e4dfbd82";
    private static final String OWNER_ID = "6748762d9758a962e4dfbd83";
    private static final String MANAGER_ID = "6748762d9758a962e4dfbd84";
    private static final String STAFF_ID = "6748762d9758a962e4dfbd85";
    private static final String KDS_ID = "6748762d9758a962e4dfbd86";

    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final TenantService tenants = mock(TenantService.class);
    private final BranchSubscription subscriptions = mock(BranchSubscription.class);
    private final BranchMutationLock mutations = mock(BranchMutationLock.class);
    private final BranchMutationLock.Lease lease = mock(BranchMutationLock.Lease.class);
    private final UserService userService = mock(UserService.class);
    private final BranchStaffService service = new BranchStaffService(
            mongo, tenants, subscriptions, mutations, userService);

    @BeforeEach
    void setUp() {
        asOwner();
        Restaurant restaurant = new Restaurant();
        restaurant.setId(RESTAURANT_ID);
        restaurant.setStatus(RestaurantStatus.active);
        when(tenants.requireRestaurant(RESTAURANT_ID)).thenReturn(restaurant);
        when(tenants.requireBranch(BRANCH_A)).thenReturn(branch(BRANCH_A, List.of(MANAGER_ID)));
        when(tenants.requireBranch(BRANCH_B)).thenReturn(branch(BRANCH_B, List.of()));
        when(mutations.acquire(RESTAURANT_ID)).thenReturn(lease);
        when(mongo.find(any(Query.class), eq(BranchStaffAssignment.class))).thenReturn(List.of());
    }

    @Test
    void listFiltersByRoleStatusSearchAndPaginates() {
        User manager = user(MANAGER_ID, "Tran Manager", "mgr@test.vn", "0901111111", Role.MANAGER, User.STATUS_ACTIVE, null);
        User staff = user(STAFF_ID, "Nguyen Staff", "staff@test.vn", "0902222222", Role.STAFF, User.STATUS_INACTIVE, BRANCH_A);
        User bannedKds = user(KDS_ID, "Le Kitchen", "kds@test.vn", "0903333333", Role.KDS, User.STATUS_BANNED, BRANCH_A);

        when(userService.findUsersByIdsInRestaurant(eq(RESTAURANT_ID), any(), eq(List.of(Role.MANAGER))))
                .thenReturn(List.of(manager));
        when(userService.findBranchAssignedUsers(RESTAURANT_ID, BRANCH_A)).thenReturn(List.of(staff, bannedKds));

        var all = service.list(BRANCH_A, null, null, null, null, 1, 20);
        assertThat(all.total()).isEqualTo(3);
        assertThat(all.items()).extracting(BranchStaffResponse::role)
                .containsExactly("MANAGER", "STAFF", "KDS");

        var onlyKds = service.list(BRANCH_A, "KDS", "BANNED", "ACTIVE", "kitchen", 1, 20);
        assertThat(onlyKds.total()).isEqualTo(1);
        assertThat(onlyKds.items().get(0).userId()).isEqualTo(KDS_ID);
        assertThat(onlyKds.items().get(0).accountStatus()).isEqualTo("BANNED");

        var inactiveOnly = service.list(BRANCH_A, null, "INACTIVE", "ACTIVE", null, 1, 20);
        assertThat(inactiveOnly.total()).isEqualTo(1);
        assertThat(inactiveOnly.items().get(0).userId()).isEqualTo(STAFF_ID);
        assertThat(inactiveOnly.items().get(0).accountStatus()).isEqualTo("INACTIVE");

        assertThatThrownBy(() -> service.list(BRANCH_A, null, "LOCKED", "ACTIVE", null, 1, 20))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getErrorCode()).isEqualTo("INVALID_STATUS");
                });
    }

    @Test
    void createManagerDelegatesToWf1AndRollsBackIfBranchUpdateFails() {
        User newMgr = user(MANAGER_ID, "New Manager", "new.mgr@test.vn", null, Role.MANAGER, User.STATUS_ACTIVE, null);
        when(userService.createOperationalAccount("new.mgr@test.vn", "Secret123", "New Manager",
                null, null, Role.MANAGER, RESTAURANT_ID, null)).thenReturn(newMgr);
        when(mongo.updateFirst(any(Query.class), any(Update.class), eq(Branch.class)))
                .thenReturn(UpdateResult.acknowledged(0, 0L, null));

        assertThatThrownBy(() -> service.create(BRANCH_A,
                new BranchStaffRequest.Create("New Manager", "new.mgr@test.vn", "Secret123", null, null, "MANAGER")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getErrorCode()).isEqualTo("BRANCH_NOT_FOUND");
                });

        verify(userService).rollbackUnassignedNewManager(MANAGER_ID, RESTAURANT_ID);
        verify(lease).close();
    }

    @Test
    void createManagerRollsBackWhenBranchUpdateThrowsException() {
        User newMgr = user(MANAGER_ID, "New Manager", "new.mgr2@test.vn", null, Role.MANAGER, User.STATUS_ACTIVE, null);
        when(userService.createOperationalAccount("new.mgr2@test.vn", "Secret123", "New Manager",
                null, null, Role.MANAGER, RESTAURANT_ID, null)).thenReturn(newMgr);
        when(mongo.updateFirst(any(Query.class), any(Update.class), eq(Branch.class)))
                .thenThrow(new RuntimeException("transient mongo error"))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        assertThatThrownBy(() -> service.create(BRANCH_A,
                new BranchStaffRequest.Create("New Manager", "new.mgr2@test.vn", "Secret123", null, null, "MANAGER")))
                .isInstanceOf(RuntimeException.class);

        verify(userService).rollbackUnassignedNewManager(MANAGER_ID, RESTAURANT_ID);
        verify(lease).close();
    }

    @Test
    void managerCannotCreateManagerAndInvalidRolesAreRejected() {
        asManager(BRANCH_A);
        assertThatThrownBy(() -> service.create(BRANCH_A,
                new BranchStaffRequest.Create("Boss", "boss@test.vn", "Secret123", null, null, "MANAGER")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getErrorCode()).isEqualTo("FORBIDDEN");
                });

        asOwner();
        for (String badRole : List.of("OWNER", "ADMIN", "SUPERUSER")) {
            assertThatThrownBy(() -> service.create(BRANCH_A,
                    new BranchStaffRequest.Create("Invalid", "inv@test.vn", "Secret123", null, null, badRole)))
                    .isInstanceOfSatisfying(ApiException.class, ex -> {
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(ex.getErrorCode()).isEqualTo("INVALID_ROLE");
                    });
        }
        verifyNoInteractions(userService);
    }

    @Test
    void assignManagerValidatesOwnerRoleActiveAndDuplicate() {
        asManager(BRANCH_A);
        assertThatThrownBy(() -> service.assignManager(BRANCH_A, new BranchStaffRequest.AssignManager(MANAGER_ID)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        asOwner();
        User staff = user(STAFF_ID, "Staff", "s@test.vn", null, Role.STAFF, User.STATUS_ACTIVE, null);
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID)).thenReturn(Optional.of(staff));
        assertThatThrownBy(() -> service.assignManager(BRANCH_A, new BranchStaffRequest.AssignManager(STAFF_ID)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("ROLE_CONFLICT"));

        User inactiveMgr = user(MANAGER_ID, "Inactive", "m@test.vn", null, Role.MANAGER, User.STATUS_INACTIVE, null);
        when(userService.findOperationalUserInRestaurant(MANAGER_ID, RESTAURANT_ID)).thenReturn(Optional.of(inactiveMgr));
        assertThatThrownBy(() -> service.assignManager(BRANCH_A, new BranchStaffRequest.AssignManager(MANAGER_ID)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("ACCOUNT_INACTIVE"));

        User bannedMgr = user(MANAGER_ID, "Banned", "m@test.vn", null, Role.MANAGER, User.STATUS_BANNED, null);
        when(userService.findOperationalUserInRestaurant(MANAGER_ID, RESTAURANT_ID)).thenReturn(Optional.of(bannedMgr));
        assertThatThrownBy(() -> service.assignManager(BRANCH_A, new BranchStaffRequest.AssignManager(MANAGER_ID)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getErrorCode()).isEqualTo("ACCOUNT_BANNED_BY_ADMIN");
                });

        User activeMgr = user(MANAGER_ID, "Active", "m@test.vn", null, Role.MANAGER, User.STATUS_ACTIVE, null);
        when(userService.findOperationalUserInRestaurant(MANAGER_ID, RESTAURANT_ID)).thenReturn(Optional.of(activeMgr));
        when(mongo.updateFirst(any(Query.class), any(Update.class), eq(Branch.class)))
                .thenReturn(UpdateResult.acknowledged(0, 0L, null));
        assertThatThrownBy(() -> service.assignManager(BRANCH_A, new BranchStaffRequest.AssignManager(MANAGER_ID)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("USER_ALREADY_ASSIGNED"));
    }

    @Test
    void assignStaffBlocksSilentOverwriteAndEnforcesManagerScope() {
        User staffInBranchB = user(STAFF_ID, "Staff B", "sb@test.vn", null, Role.STAFF, User.STATUS_ACTIVE, BRANCH_B);
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID)).thenReturn(Optional.of(staffInBranchB));

        // Without transfer=true, Owner gets ASSIGNMENT_CONFLICT (no silent overwrite).
        assertThatThrownBy(() -> service.assignStaff(BRANCH_A, STAFF_ID, new BranchStaffRequest.AssignStaff("STAFF", false)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getErrorCode()).isEqualTo("ASSIGNMENT_CONFLICT");
                });

        // Manager of Branch A cannot steal Staff from unassigned Branch B even with transfer=true.
        asManager(BRANCH_A);
        Restaurant r = new Restaurant();
        r.setId(RESTAURANT_ID);
        when(mongo.findOne(any(Query.class), eq(Restaurant.class))).thenReturn(r);
        assertThatThrownBy(() -> service.assignStaff(BRANCH_A, STAFF_ID, new BranchStaffRequest.AssignStaff("STAFF", true)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void updateBlocksPrivilegeEscalationAndAllowsStaffToKdsChange() {
        User staff = user(STAFF_ID, "Staff A", "sa@test.vn", "0901234567", Role.STAFF, User.STATUS_ACTIVE, BRANCH_A);
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID)).thenReturn(Optional.of(staff));

        assertThatThrownBy(() -> service.update(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.Update(null, null, null, "MANAGER", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getErrorCode()).isEqualTo("ROLE_CONFLICT");
                });

        User updatedKds = user(STAFF_ID, "Kitchen A", "sa@test.vn", "0901234567", Role.KDS, User.STATUS_ACTIVE, BRANCH_A);
        when(userService.updateOperationalAccountProfile(STAFF_ID, RESTAURANT_ID, Role.STAFF, BRANCH_A,
                "Kitchen A", null, null, Role.KDS)).thenReturn(Optional.of(updatedKds));

        BranchStaffResponse response = service.update(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.Update("Kitchen A", null, null, "KDS", null));
        assertThat(response.fullName()).isEqualTo("Kitchen A");
        assertThat(response.role()).isEqualTo("KDS");
        assertThat(response.branchId()).isEqualTo(BRANCH_A);

        // Manager cannot change operational role (not even STAFF -> KDS) because BM03 is unconfirmed.
        asManager(BRANCH_A);
        Restaurant r = new Restaurant();
        r.setId(RESTAURANT_ID);
        when(mongo.findOne(any(Query.class), eq(Restaurant.class))).thenReturn(r);
        assertThatThrownBy(() -> service.update(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.Update(null, null, null, "KDS", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getErrorCode()).isEqualTo("FORBIDDEN");
                });
    }

    @Test
    void compensatesPrimaryWriteWhenBranchStaffAssignmentPersistenceFails() {
        // 1. Create STAFF -> assignment metadata write fails -> newly created User is rolled back.
        User newStaff = user(STAFF_ID, "New Staff", "new.staff@test.vn", null, Role.STAFF, User.STATUS_ACTIVE, BRANCH_A);
        when(userService.createOperationalAccount("new.staff@test.vn", "Secret123", "New Staff",
                null, null, Role.STAFF, RESTAURANT_ID, BRANCH_A)).thenReturn(newStaff);
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(BranchStaffAssignment.class))).thenThrow(new RuntimeException("assignment store down"));

        assertThatThrownBy(() -> service.create(BRANCH_A,
                new BranchStaffRequest.Create("New Staff", "new.staff@test.vn", "Secret123", null, null, "STAFF")))
                .isInstanceOf(RuntimeException.class);
        verify(userService).rollbackNewlyCreatedOperationalUser(STAFF_ID, RESTAURANT_ID, Role.STAFF, BRANCH_A);

        // 2. Assign STAFF -> assignment metadata write fails -> User.branchId is cleared back.
        User unassigned = user(STAFF_ID, "Free Staff", "free@test.vn", null, Role.STAFF, User.STATUS_ACTIVE, null);
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID)).thenReturn(Optional.of(unassigned));
        when(userService.assignSingleBranch(STAFF_ID, RESTAURANT_ID, Role.STAFF, null, BRANCH_A))
                .thenReturn(Optional.of(newStaff));

        assertThatThrownBy(() -> service.assignStaff(BRANCH_A, STAFF_ID, new BranchStaffRequest.AssignStaff("STAFF", false)))
                .isInstanceOf(RuntimeException.class);
        verify(userService).clearSingleBranch(STAFF_ID, RESTAURANT_ID, Role.STAFF, BRANCH_A);

        // 3. Remove assignment -> metadata write fails -> User.branchId is restored.
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID)).thenReturn(Optional.of(newStaff));
        when(userService.clearSingleBranch(STAFF_ID, RESTAURANT_ID, Role.STAFF, BRANCH_A))
                .thenReturn(Optional.of(unassigned));
        assertThatThrownBy(() -> service.removeAssignment(BRANCH_A, STAFF_ID))
                .isInstanceOf(RuntimeException.class);
        verify(userService, org.mockito.Mockito.times(2))
                .assignSingleBranch(STAFF_ID, RESTAURANT_ID, Role.STAFF, null, BRANCH_A);

        // 4. Transfer in update -> metadata write fails -> User snapshot is restored.
        User moved = user(STAFF_ID, "Renamed", "new.staff@test.vn", null, Role.STAFF, User.STATUS_ACTIVE, BRANCH_B);
        when(userService.updateOperationalAccountProfile(STAFF_ID, RESTAURANT_ID, Role.STAFF, BRANCH_A,
                "Renamed", null, null, null, BRANCH_B)).thenReturn(Optional.of(moved));
        assertThatThrownBy(() -> service.update(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.Update("Renamed", null, null, null, BRANCH_B)))
                .isInstanceOf(RuntimeException.class);
        verify(userService).restoreOperationalAccountSnapshot(
                STAFF_ID, RESTAURANT_ID, Role.STAFF, BRANCH_B,
                "New Staff", null, null, Role.STAFF, BRANCH_A);
    }

    @Test
    void updateBlocksBannedAccountAndBlocksInactiveBranchTransfer() {
        User bannedStaff = user(STAFF_ID, "Banned", "b@test.vn", null, Role.STAFF, User.STATUS_BANNED, BRANCH_A);
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID)).thenReturn(Optional.of(bannedStaff));
        assertThatThrownBy(() -> service.update(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.Update("New Name", null, null, null, null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getErrorCode()).isEqualTo("ACCOUNT_BANNED_BY_ADMIN");
                });

        User inactiveStaff = user(STAFF_ID, "Locked", "l@test.vn", null, Role.STAFF, User.STATUS_INACTIVE, BRANCH_A);
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID)).thenReturn(Optional.of(inactiveStaff));
        assertThatThrownBy(() -> service.update(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.Update(null, null, null, null, BRANCH_B)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getErrorCode()).isEqualTo("ACCOUNT_INACTIVE");
                });
    }

    @Test
    void removeAssignmentPreservesActiveAccountStatusAndMarksRemoved() {
        User staff = user(STAFF_ID, "Staff A", "sa@test.vn", null, Role.STAFF, User.STATUS_ACTIVE, BRANCH_A);
        User unassigned = user(STAFF_ID, "Staff A", "sa@test.vn", null, Role.STAFF, User.STATUS_ACTIVE, null);
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID)).thenReturn(Optional.of(staff));
        when(userService.clearSingleBranch(STAFF_ID, RESTAURANT_ID, Role.STAFF, BRANCH_A))
                .thenReturn(Optional.of(unassigned));

        BranchStaffAssignment removedMeta = new BranchStaffAssignment();
        removedMeta.setAssignedAt(Instant.parse("2026-12-01T00:00:00Z"));
        removedMeta.setStatus(BranchAssignmentStatus.REMOVED);
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(BranchStaffAssignment.class))).thenReturn(removedMeta);

        BranchStaffResponse result = service.removeAssignment(BRANCH_A, STAFF_ID);
        assertThat(result.accountStatus()).isEqualTo("ACTIVE");
        assertThat(result.assignmentStatus()).isEqualTo("REMOVED");
        assertThat(result.removedAt()).isNotNull();
        verify(userService, never()).updateOperationalAccountStatus(any(), any(), any(), any(), eq(false));
    }

    @Test
    void updateStatusBlocksSelfLockAdminBannedAndConflictingPayload() {
        assertThatThrownBy(() -> service.updateAccountStatus(BRANCH_A, OWNER_ID,
                new BranchStaffRequest.StatusUpdate("INACTIVE", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getErrorCode()).isEqualTo("CANNOT_MODIFY_SELF");
                });

        assertThatThrownBy(() -> service.updateAccountStatus(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.StatusUpdate("ACTIVE", false)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getErrorCode()).isEqualTo("INVALID_REQUEST");
                });

        assertThatThrownBy(() -> service.updateAccountStatus(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.StatusUpdate("LOCKED", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getErrorCode()).isEqualTo("INVALID_STATUS");
                });

        assertThatThrownBy(() -> service.updateAccountStatus(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.StatusUpdate("BANNED", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getErrorCode()).isEqualTo("INVALID_STATUS");
                });

        User bannedStaff = user(STAFF_ID, "Banned", "ban@test.vn", null, Role.STAFF, User.STATUS_BANNED, BRANCH_A);
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID)).thenReturn(Optional.of(bannedStaff));
        assertThatThrownBy(() -> service.updateAccountStatus(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.StatusUpdate("ACTIVE", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getErrorCode()).isEqualTo("ACCOUNT_BANNED_BY_ADMIN");
                });
    }

    @Test
    void updateStatusRequiresConfirmationWhenLockingMultiBranchManager() {
        User manager = user(MANAGER_ID, "Multi Mgr", "multi@test.vn", null, Role.MANAGER, User.STATUS_ACTIVE, null);
        User lockedManager = user(MANAGER_ID, "Multi Mgr", "multi@test.vn", null, Role.MANAGER, User.STATUS_INACTIVE, null);
        when(userService.findOperationalUserInRestaurant(MANAGER_ID, RESTAURANT_ID)).thenReturn(Optional.of(manager));
        when(mongo.count(any(Query.class), eq(Branch.class))).thenReturn(1L);

        assertThatThrownBy(() -> service.updateAccountStatus(BRANCH_A, MANAGER_ID,
                new BranchStaffRequest.StatusUpdate("INACTIVE", null, false)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getErrorCode()).isEqualTo("MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION");
                });
        verify(userService, never()).updateOperationalAccountStatus(any(), any(), any(), any(), eq(false));

        when(userService.updateOperationalAccountStatus(MANAGER_ID, RESTAURANT_ID, Role.MANAGER, null, false))
                .thenReturn(Optional.of(lockedManager));
        BranchStaffResponse locked = service.updateAccountStatus(BRANCH_A, MANAGER_ID,
                new BranchStaffRequest.StatusUpdate("INACTIVE", null, true));
        assertThat(locked.accountStatus()).isEqualTo("INACTIVE");
    }

    @Test
    void updateStatusDistinguishesConcurrentUnassignmentFromAdminBan() {
        User staff = user(STAFF_ID, "Staff", "s@test.vn", null, Role.STAFF, User.STATUS_ACTIVE, BRANCH_A);
        User movedStaff = user(STAFF_ID, "Staff", "s@test.vn", null, Role.STAFF, User.STATUS_ACTIVE, BRANCH_B);
        when(userService.findOperationalUserInRestaurant(STAFF_ID, RESTAURANT_ID))
                .thenReturn(Optional.of(staff))
                .thenReturn(Optional.of(movedStaff));
        when(userService.updateOperationalAccountStatus(STAFF_ID, RESTAURANT_ID, Role.STAFF, BRANCH_A, false))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateAccountStatus(BRANCH_A, STAFF_ID,
                new BranchStaffRequest.StatusUpdate("INACTIVE", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getErrorCode()).isEqualTo("USER_NOT_FOUND");
                });
    }

    @Test
    void staffAndKdsRolesAreDeniedAndInaccessibleBranchReturns404() {
        when(tenants.currentContext()).thenReturn(new TenantContext(STAFF_ID, Role.STAFF,
                TenantContext.Scope.ASSIGNED_BRANCHES, RESTAURANT_ID, Set.of(BRANCH_A)));
        assertThatThrownBy(() -> service.list(BRANCH_A, null, null, null, null, 1, 20))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        when(tenants.currentContext()).thenReturn(new TenantContext(KDS_ID, Role.KDS,
                TenantContext.Scope.KITCHEN, RESTAURANT_ID, Set.of(BRANCH_A)));
        assertThatThrownBy(() -> service.list(BRANCH_A, null, null, null, null, 1, 20))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        asOwner();
        when(tenants.requireBranch(BRANCH_B)).thenThrow(ApiException.forbidden("denied"));
        assertThatThrownBy(() -> service.list(BRANCH_B, null, null, null, null, 1, 20))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getErrorCode()).isEqualTo("BRANCH_NOT_FOUND");
                });
    }

    private void asOwner() {
        when(tenants.currentContext()).thenReturn(new TenantContext(OWNER_ID, Role.OWNER,
                TenantContext.Scope.RESTAURANT, RESTAURANT_ID, Set.of()));
    }

    private void asManager(String assignedBranch) {
        when(tenants.currentContext()).thenReturn(new TenantContext(MANAGER_ID, Role.MANAGER,
                TenantContext.Scope.ASSIGNED_BRANCHES, RESTAURANT_ID, Set.of(assignedBranch)));
    }

    private static Branch branch(String id, List<String> managers) {
        Branch b = new Branch();
        b.setId(id);
        b.setRestaurantId(RESTAURANT_ID);
        b.setManagerIds(new ArrayList<>(managers));
        b.setIsActive(true);
        b.setIsDeleted(false);
        return b;
    }

    private static User user(String id, String name, String email, String phone, Role role, String status, String branchId) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setEmail(email);
        u.setPhone(phone);
        u.setRole(role);
        u.setStatus(status);
        u.setRestaurantId(RESTAURANT_ID);
        u.setBranchId(branchId);
        u.setIsVerified(true);
        u.setIsFirstLogin(true);
        u.setCreatedAt(Instant.parse("2026-12-01T00:00:00Z"));
        u.setUpdatedAt(Instant.parse("2026-12-01T00:00:00Z"));
        return u;
    }
}
