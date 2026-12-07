package com.dineaura.service;

import com.dineaura.dto.request.CreateStaffRequest;
import com.dineaura.dto.request.UpdateStaffRequest;
import com.dineaura.dto.response.StaffAccountView;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Branch;
import com.dineaura.model.PlanSnapshot;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Subscription;
import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.BranchRepository;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.repository.UserRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.util.PasswordPolicy;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StaffAccountServiceTest {
    @Mock UserRepository userRepository;
    @Mock BranchRepository branchRepository;
    @Mock RestaurantRepository restaurantRepository;
    @Mock SubscriptionService subscriptionService;
    @Mock SessionService sessionService;
    @Mock EmailService emailService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock MongoTemplate mongoTemplate;
    @InjectMocks StaffAccountService service;

    final String restaurantId = new ObjectId().toHexString();
    final String otherRestaurantId = new ObjectId().toHexString();
    final String branchA = new ObjectId().toHexString();
    final String branchB = new ObjectId().toHexString();
    final AuthUser owner = new AuthUser(new ObjectId().toHexString(), "o@x.com", "Owner", Role.OWNER, restaurantId, null);
    final AuthUser managerA = new AuthUser(new ObjectId().toHexString(), "m@x.com", "Manager A", Role.MANAGER,
            restaurantId, branchA);

    Restaurant restaurant;
    final java.util.Map<String, Branch> branches = new java.util.HashMap<>();

    @BeforeEach
    void setUp() {
        restaurant = new Restaurant();
        restaurant.setId(restaurantId);
        restaurant.setName("Quan A");
        restaurant.setStatus(Restaurant.STATUS_ACTIVE);
        when(restaurantRepository.findById(restaurantId)).thenReturn(Optional.of(restaurant));

        when(branchRepository.findAllById(any())).thenAnswer(inv -> {
            List<Branch> found = new java.util.ArrayList<>();
            for (Object id : (Iterable<?>) inv.getArgument(0)) {
                Branch b = branches.get(id);
                if (b != null) found.add(b);
            }
            return found;
        });
        branch(branchA, restaurantId);
        branch(branchB, restaurantId);

        when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "HASH(" + inv.getArgument(0) + ")");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(new ObjectId().toHexString());
            return u;
        });
        when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(subscriptionService.findCurrent(restaurantId)).thenReturn(Optional.empty());
    }

    private Branch branch(String id, String ofRestaurant) {
        Branch b = new Branch();
        b.setId(id);
        b.setName("CN " + id.substring(20));
        b.setRestaurantId(ofRestaurant);
        branches.put(id, b);
        when(branchRepository.findById(id)).thenReturn(Optional.of(b));
        return b;
    }

    private User staff(Role role, String ofRestaurant, String branchId) {
        User u = new User();
        u.setId(new ObjectId().toHexString());
        u.setEmail(u.getId() + "@x.com");
        u.setName("Nhan vien");
        u.setRole(role);
        u.setRestaurantId(ofRestaurant);
        u.setBranchId(branchId);
        u.setPassword("HASH(old)");
        when(userRepository.findById(u.getId())).thenReturn(Optional.of(u));
        return u;
    }

    private static String code(Throwable t) {
        return ((ApiException) t).getErrorCode();
    }

    private static CreateStaffRequest req(String email, Role role, String branchId) {
        return new CreateStaffRequest(email, "  Nguyen Van A ", " 0901234567 ", role, branchId);
    }

    // ---- tao tai khoan ----

    @Test
    void ownerCreatesStaffWithTemporaryPasswordThatIsEmailedNotReturned() {
        StaffAccountView view = service.create(owner, req("Bep@X.com", Role.KDS, branchA));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        User user = saved.getValue();
        assertThat(user.getEmail()).isEqualTo("bep@x.com");
        assertThat(user.getName()).isEqualTo("Nguyen Van A");
        assertThat(user.getPhone()).isEqualTo("0901234567");
        assertThat(user.getRole()).isEqualTo(Role.KDS);
        assertThat(user.getRestaurantId()).isEqualTo(restaurantId);
        assertThat(user.getBranchId()).isEqualTo(branchA);
        assertThat(user.getIsVerified()).isTrue();
        assertThat(user.getIsFirstLogin()).isTrue();   // bat buoc doi mat khau o lan dang nhap dau
        assertThat(user.accountActive()).isTrue();

        ArgumentCaptor<String> temp = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendStaffAccount(eq("bep@x.com"), eq("Nguyen Van A"), eq("Quan A"), eq(Role.KDS),
                temp.capture());
        assertThat(user.getPassword()).isEqualTo("HASH(" + temp.getValue() + ")");   // luu hash cua dung mat khau da gui
        assertThat(view.toString()).doesNotContain(temp.getValue()).doesNotContain("HASH");
        assertThat(view.branchName()).isNotNull();
    }

    @Test
    void creatingAManagerRegistersThemOnTheBranch() {
        StaffAccountView view = service.create(owner, req("m1@x.com", Role.MANAGER, branchB));

        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(mongoTemplate).updateFirst(any(Query.class), update.capture(), eq(Branch.class));
        assertThat(update.getValue().getUpdateObject().toString()).contains("$addToSet", "managerIds");
        assertThat(view.role()).isEqualTo("MANAGER");
    }

    @Test
    void ownerMustPickABranchBelongingToTheirRestaurant() {
        assertThatThrownBy(() -> service.create(owner, req("a@x.com", Role.STAFF, null)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("BRANCH_REQUIRED"));

        String foreign = new ObjectId().toHexString();
        branch(foreign, otherRestaurantId);
        assertThatThrownBy(() -> service.create(owner, req("a@x.com", Role.STAFF, foreign)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("BRANCH_NOT_FOUND"));

        Branch deleted = branch(new ObjectId().toHexString(), restaurantId);
        deleted.setIsDeleted(true);
        assertThatThrownBy(() -> service.create(owner, req("a@x.com", Role.STAFF, deleted.getId())))
                .satisfies(e -> assertThat(code(e)).isEqualTo("BRANCH_NOT_FOUND"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void ownerAndAdminRolesCannotBeCreatedThroughThisApi() {
        for (Role role : new Role[]{Role.OWNER, Role.ADMIN}) {
            assertThatThrownBy(() -> service.create(owner, req("a@x.com", role, branchA)))
                    .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(403));
        }
        verify(userRepository, never()).save(any());
    }

    @Test
    void managerCreatesOnlyStaffOrKdsInTheirOwnBranch() {
        // branchId trong request bi bo qua / khong duoc khac chi nhanh cua minh
        service.create(managerA, req("s1@x.com", Role.STAFF, null));
        service.create(managerA, req("s2@x.com", Role.KDS, branchA));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).allMatch(u -> branchA.equals(u.getBranchId()));

        assertThatThrownBy(() -> service.create(managerA, req("s3@x.com", Role.STAFF, branchB)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(403));
        assertThatThrownBy(() -> service.create(managerA, req("m2@x.com", Role.MANAGER, branchA)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(403));
    }

    @Test
    void staffRolesCannotManageAccountsAtAll() {
        AuthUser staff = new AuthUser(new ObjectId().toHexString(), "s@x.com", "S", Role.STAFF, restaurantId, branchA);

        assertThatThrownBy(() -> service.create(staff, req("a@x.com", Role.STAFF, branchA)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(403));
        assertThatThrownBy(() -> service.list(staff, null, null, null, null, null, null))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(403));
    }

    @Test
    void duplicateEmailIsRejectedBothByCheckAndByUniqueIndexRace() {
        when(userRepository.existsByEmailIgnoreCase("dup@x.com")).thenReturn(true);
        assertThatThrownBy(() -> service.create(owner, req("dup@x.com", Role.STAFF, branchA)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("EMAIL_EXISTS"));

        // hai request cung luc: kiem tra truoc qua duoc nhung unique index chan request thu hai
        when(userRepository.save(any(User.class))).thenThrow(new DuplicateKeyException("E11000"));
        assertThatThrownBy(() -> service.create(owner, req("race@x.com", Role.STAFF, branchA)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("EMAIL_EXISTS"));
        verify(emailService, never()).sendStaffAccount(any(), any(), any(), any(), any());
    }

    @Test
    void planStaffLimitIsEnforced() {
        PlanSnapshot plan = new PlanSnapshot();
        plan.setName("Basic");
        plan.setMaxStaff(5);
        Subscription sub = new Subscription();
        sub.setPlan(plan);
        when(subscriptionService.findCurrent(restaurantId)).thenReturn(Optional.of(sub));

        when(mongoTemplate.count(any(Query.class), eq(User.class))).thenReturn(4L);
        service.create(owner, req("ok@x.com", Role.STAFF, branchA));   // con cho thu 5

        when(mongoTemplate.count(any(Query.class), eq(User.class))).thenReturn(5L);
        assertThatThrownBy(() -> service.create(owner, req("full@x.com", Role.STAFF, branchA)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PLAN_LIMIT_EXCEEDED"));

        plan.setMaxStaff(null);   // khong gioi han
        service.create(owner, req("unlimited@x.com", Role.STAFF, branchA));
    }

    @Test
    void lockedRestaurantCannotAddAccounts() {
        restaurant.setStatus(Restaurant.STATUS_INACTIVE);

        assertThatThrownBy(() -> service.create(owner, req("a@x.com", Role.STAFF, branchA)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("RESTAURANT_INACTIVE"));
    }

    @Test
    void ownerWithoutRestaurantGetsAClearError() {
        AuthUser noRestaurant = new AuthUser(owner.id(), "o@x.com", "O", Role.OWNER, null, null);

        assertThatThrownBy(() -> service.create(noRestaurant, req("a@x.com", Role.STAFF, branchA)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("RESTAURANT_REQUIRED"));
    }

    // ---- cung co lap theo nha hang / chi nhanh ----

    @Test
    void accountsOfOtherRestaurantsOrOtherRolesLookNonexistent() {
        User foreign = staff(Role.STAFF, otherRestaurantId, branchA);
        User ownerAccount = staff(Role.OWNER, restaurantId, null);
        User admin = staff(Role.ADMIN, null, null);

        for (User target : List.of(foreign, ownerAccount, admin)) {
            assertThatThrownBy(() -> service.get(owner, target.getId()))
                    .satisfies(e -> assertThat(code(e)).isEqualTo("STAFF_NOT_FOUND"));
            assertThatThrownBy(() -> service.setActive(owner, target.getId(), false))
                    .satisfies(e -> assertThat(code(e)).isEqualTo("STAFF_NOT_FOUND"));
            assertThatThrownBy(() -> service.resetPassword(owner, target.getId()))
                    .satisfies(e -> assertThat(code(e)).isEqualTo("STAFF_NOT_FOUND"));
        }
        verify(sessionService, never()).terminateAll(any());
        verify(emailService, never()).sendStaffAccount(any(), any(), any(), any(), any());
        assertThatThrownBy(() -> service.get(owner, "not-an-id"))
                .satisfies(e -> assertThat(code(e)).isEqualTo("INVALID_ID"));
    }

    @Test
    void managerSeesOnlyStaffAndKdsOfTheirOwnBranch() {
        User sameBranch = staff(Role.STAFF, restaurantId, branchA);
        User otherBranch = staff(Role.STAFF, restaurantId, branchB);
        User peerManager = staff(Role.MANAGER, restaurantId, branchA);

        assertThat(service.get(managerA, sameBranch.getId()).id()).isEqualTo(sameBranch.getId());
        for (User hidden : List.of(otherBranch, peerManager)) {
            assertThatThrownBy(() -> service.get(managerA, hidden.getId()))
                    .satisfies(e -> assertThat(code(e)).isEqualTo("STAFF_NOT_FOUND"));
            assertThatThrownBy(() -> service.setActive(managerA, hidden.getId(), false))
                    .satisfies(e -> assertThat(code(e)).isEqualTo("STAFF_NOT_FOUND"));
        }
        // chu nha hang thi thay du
        assertThat(service.get(owner, otherBranch.getId()).id()).isEqualTo(otherBranch.getId());
        assertThat(service.get(owner, peerManager.getId()).role()).isEqualTo("MANAGER");
    }

    @Test
    void listRejectsBadFilters() {
        assertThatThrownBy(() -> service.list(owner, "OWNER", null, null, null, null, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo("INVALID_ROLE"));
        assertThatThrownBy(() -> service.list(managerA, "MANAGER", null, null, null, null, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo("INVALID_ROLE"));
        assertThatThrownBy(() -> service.list(owner, null, null, "deleted", null, null, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo("INVALID_STATUS"));
    }

    // ---- sua ----

    @Test
    void updateChangesProfileRoleAndBranchAndKeepsManagerIdsInSync() {
        User user = staff(Role.MANAGER, restaurantId, branchA);

        StaffAccountView view = service.update(owner, user.getId(),
                new UpdateStaffRequest(" Ten Moi ", "0999", Role.STAFF, branchB));

        assertThat(user.getName()).isEqualTo("Ten Moi");
        assertThat(user.getPhone()).isEqualTo("0999");
        assertThat(user.getRole()).isEqualTo(Role.STAFF);
        assertThat(user.getBranchId()).isEqualTo(branchB);
        assertThat(view.branchId()).isEqualTo(branchB);
        // het la manager -> go khoi danh sach quan ly chi nhanh cu
        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(mongoTemplate).updateFirst(any(Query.class), update.capture(), eq(Branch.class));
        assertThat(update.getValue().getUpdateObject().toString()).contains("$pull", "managerIds");
    }

    @Test
    void updateCannotMoveStaffToAnotherRestaurantsBranchOrGiveOwnerRole() {
        User user = staff(Role.STAFF, restaurantId, branchA);
        String foreign = new ObjectId().toHexString();
        branch(foreign, otherRestaurantId);

        assertThatThrownBy(() -> service.update(owner, user.getId(), new UpdateStaffRequest(null, null, null, foreign)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("BRANCH_NOT_FOUND"));
        assertThatThrownBy(() -> service.update(owner, user.getId(), new UpdateStaffRequest(null, null, Role.OWNER, null)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(403));
        assertThat(user.getRole()).isEqualTo(Role.STAFF);
        assertThat(user.getBranchId()).isEqualTo(branchA);
    }

    @Test
    void managerCannotPromoteOrMoveStaff() {
        User user = staff(Role.STAFF, restaurantId, branchA);

        assertThatThrownBy(() -> service.update(managerA, user.getId(), new UpdateStaffRequest(null, null, Role.MANAGER, null)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(403));
        assertThatThrownBy(() -> service.update(managerA, user.getId(), new UpdateStaffRequest(null, null, null, branchB)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(403));
        // doi ten / sdt thi duoc
        service.update(managerA, user.getId(), new UpdateStaffRequest("Moi", null, null, null));
        assertThat(user.getName()).isEqualTo("Moi");
    }

    // ---- khoa / mo khoa / dat lai mat khau ----

    @Test
    void lockingEndsEverySessionAndUnlockingClearsTheTemporaryLock() {
        User user = staff(Role.STAFF, restaurantId, branchA);

        StaffAccountView locked = service.setActive(owner, user.getId(), false);
        assertThat(locked.status()).isEqualTo("inactive");
        assertThat(locked.isActive()).isFalse();
        verify(sessionService).terminateAll(user.getId());

        user.setFailedLoginAttempts(5);
        user.setLockedUntil(java.time.Instant.now().plusSeconds(600));
        StaffAccountView unlocked = service.setActive(owner, user.getId(), true);
        assertThat(unlocked.isActive()).isTrue();
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void ownerCannotUnlockAnAccountBannedBySuperAdmin() {
        User user = staff(Role.STAFF, restaurantId, branchA);
        user.setStatus(User.STATUS_BANNED);

        assertThatThrownBy(() -> service.setActive(owner, user.getId(), true))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus().value()).isEqualTo(403);
                    assertThat(e.getErrorCode()).isEqualTo("ACCOUNT_BANNED_BY_ADMIN");
                });
        assertThat(user.getStatus()).isEqualTo(User.STATUS_BANNED);

        // khoa them thi khong ha cap tu banned xuong inactive
        service.setActive(owner, user.getId(), false);
        assertThat(user.getStatus()).isEqualTo(User.STATUS_BANNED);
    }

    @Test
    void resetPasswordIssuesNewTemporaryPasswordAndEndsOldSessions() {
        User user = staff(Role.KDS, restaurantId, branchA);
        user.setFailedLoginAttempts(4);

        service.resetPassword(owner, user.getId());

        ArgumentCaptor<String> temp = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendStaffAccount(eq(user.getEmail()), eq("Nhan vien"), eq("Quan A"), eq(Role.KDS),
                temp.capture());
        assertThat(user.getPassword()).isEqualTo("HASH(" + temp.getValue() + ")");
        assertThat(user.getIsFirstLogin()).isTrue();
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getTokensValidAfter()).isNotNull();
        verify(sessionService).revokeAllRefresh(user.getId());
    }

    // ---- mat khau tam ----

    @Test
    void temporaryPasswordsFollowThePasswordPolicyAndDoNotRepeat() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            String p = service.generateTempPassword();
            assertThat(p).hasSize(12).matches(PasswordPolicy.PATTERN).doesNotContain("0", "O", "1", "l", "I");
            assertThat(p.length()).isBetween(PasswordPolicy.MIN_LENGTH, PasswordPolicy.MAX_LENGTH);
            seen.add(p);
        }
        assertThat(seen).hasSize(500);
    }
}
