package com.dineaura.user;

import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.user.dto.UpdateProfileRequest;
import com.dineaura.user.dto.UserResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceTest {
    private static final String USER_ID = "6748762d9758a962e4dfbd81";
    private static final String RESTAURANT_ID = "6748762d9758a962e4dfbd80";
    private static final String BRANCH_ID = "6748762d9758a962e4dfbd82";
    private static final String BRANCH_B_ID = "6748762d9758a962e4dfbd83";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final TenantService tenants = mock(TenantService.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final UserService service = new UserService(userRepository, tenants, mongo, passwordEncoder);

    @Test
    void getAndUpdateProfilePreserveWf1Contract() {
        User current = new User();
        current.setId(USER_ID);
        current.setEmail("owner@dineaura.vn");
        current.setName("Owner Old");
        current.setRole(Role.OWNER);
        current.setStatus(User.STATUS_ACTIVE);
        current.setIsVerified(true);

        when(tenants.getCurrentUserId()).thenReturn(USER_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(current));

        UserResponse profile = service.getProfile();
        assertThat(profile.id()).isEqualTo(USER_ID);
        assertThat(profile.email()).isEqualTo("owner@dineaura.vn");

        User updated = new User();
        updated.setId(USER_ID);
        updated.setEmail("owner@dineaura.vn");
        updated.setName("Owner New");
        updated.setPhone("0901234567");
        updated.setRole(Role.OWNER);
        updated.setStatus(User.STATUS_ACTIVE);
        updated.setIsVerified(true);

        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(User.class)))
                .thenReturn(updated);

        UserResponse after = service.updateProfile(new UpdateProfileRequest(" Owner New ", " 0901234567 ", null));
        assertThat(after.name()).isEqualTo("Owner New");
        assertThat(after.phone()).isEqualTo("0901234567");
    }

    @Test
    void createOperationalAccountRequiresValidPasswordAndHashesWithBcrypt() {
        assertThatThrownBy(() -> service.createOperationalAccount(
                "staff@test.vn", null, "Staff A", null, null, Role.STAFF, RESTAURANT_ID, BRANCH_ID))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getErrorCode()).isEqualTo("PASSWORD_REQUIRED");
                });

        assertThatThrownBy(() -> service.createOperationalAccount(
                "staff@test.vn", "   ", "Staff A", null, null, Role.STAFF, RESTAURANT_ID, BRANCH_ID))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("PASSWORD_REQUIRED"));

        assertThatThrownBy(() -> service.createOperationalAccount(
                "staff@test.vn", "12345", "Staff A", null, null, Role.STAFF, RESTAURANT_ID, BRANCH_ID))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("INVALID_PASSWORD"));

        assertThatThrownBy(() -> service.createOperationalAccount(
                "staff@test.vn", "a".repeat(73), "Staff A", null, null, Role.STAFF, RESTAURANT_ID, BRANCH_ID))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("INVALID_PASSWORD"));

        when(userRepository.existsByEmailIgnoreCase("mgr@test.vn")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(USER_ID);
            return u;
        });

        User created = service.createOperationalAccount(
                "MGR@Test.vn", "SecurePass123", "Manager One", " 0901234567 ", " ", Role.MANAGER, RESTAURANT_ID, BRANCH_ID);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("mgr@test.vn");
        assertThat(saved.getPassword()).isNotEqualTo("SecurePass123");
        assertThat(passwordEncoder.matches("SecurePass123", saved.getPassword())).isTrue();
        assertThat(saved.getBranchId()).isNull();
        assertThat(saved.getIsVerified()).isTrue();
        assertThat(saved.getIsFirstLogin()).isTrue();
        assertThat(saved.getStatus()).isEqualTo(User.STATUS_ACTIVE);
        assertThat(saved.getAvatar()).isNull();
        assertThat(created.getId()).isEqualTo(USER_ID);
    }

    @Test
    void createOperationalAccountMapsDuplicateKeyTo409() {
        when(userRepository.existsByEmailIgnoreCase("dup@test.vn")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatThrownBy(() -> service.createOperationalAccount(
                "dup@test.vn", "ValidPass123", "Dup", null, null, Role.STAFF, RESTAURANT_ID, BRANCH_ID))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getErrorCode()).isEqualTo("DUPLICATE_EMAIL");
                });
    }

    @Test
    void updateOperationalAccountProfileBlocksManagerRoleTransitionAndSupportsAtomicTransfer() {
        assertThatThrownBy(() -> service.updateOperationalAccountProfile(
                USER_ID, RESTAURANT_ID, Role.STAFF, BRANCH_ID, "New", null, null, Role.MANAGER, null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getErrorCode()).isEqualTo("ROLE_CONFLICT");
                });

        assertThatThrownBy(() -> service.updateOperationalAccountProfile(
                USER_ID, RESTAURANT_ID, Role.MANAGER, null, "New", null, null, null, BRANCH_B_ID))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getErrorCode()).isEqualTo("ROLE_CONFLICT");
                });

        User moved = new User();
        moved.setId(USER_ID);
        moved.setRole(Role.KDS);
        moved.setBranchId(BRANCH_B_ID);
        moved.setStatus(User.STATUS_ACTIVE);
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(User.class)))
                .thenReturn(moved);

        Optional<User> result = service.updateOperationalAccountProfile(
                USER_ID, RESTAURANT_ID, Role.STAFF, BRANCH_ID, "Kitchen Staff", "", null, Role.KDS, BRANCH_B_ID);
        assertThat(result).isPresent();
        assertThat(result.get().getRole()).isEqualTo(Role.KDS);
        assertThat(result.get().getBranchId()).isEqualTo(BRANCH_B_ID);

        ArgumentCaptor<Query> queryCaptor = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Update> updateCaptor = ArgumentCaptor.forClass(Update.class);
        verify(mongo).findAndModify(queryCaptor.capture(), updateCaptor.capture(), any(FindAndModifyOptions.class), eq(User.class));
        assertThat(queryCaptor.getValue().getQueryObject().toString()).contains("status");
        assertThat(updateCaptor.getValue().getUpdateObject().toString()).contains(BRANCH_B_ID);
    }

    @Test
    void updateOperationalAccountStatusExcludesBannedAccountsInQuery() {
        User locked = new User();
        locked.setId(USER_ID);
        locked.setStatus(User.STATUS_INACTIVE);
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(User.class)))
                .thenReturn(locked);

        Optional<User> updated = service.updateOperationalAccountStatus(USER_ID, RESTAURANT_ID, Role.STAFF, BRANCH_ID, false);
        assertThat(updated).isPresent();
        assertThat(updated.get().getStatus()).isEqualTo(User.STATUS_INACTIVE);

        ArgumentCaptor<Query> queryCaptor = ArgumentCaptor.forClass(Query.class);
        verify(mongo).findAndModify(queryCaptor.capture(), any(Update.class), any(FindAndModifyOptions.class), eq(User.class));
        assertThat(queryCaptor.getValue().getQueryObject().toString()).contains("banned");
    }
}
