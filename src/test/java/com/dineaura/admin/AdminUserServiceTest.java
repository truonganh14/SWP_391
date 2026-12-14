package com.dineaura.admin;

import com.dineaura.auth.AuthService;
import com.dineaura.common.ApiException;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.core.query.UpdateDefinition;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SPEC WF1: BR1-7 (ADMIN khoa), BR1-9 (ADMIN mo khoa tam), BR1-11 (khoa thi thu hoi token). */
class AdminUserServiceTest {
    private static final String ADMIN_ID = "6748762d9758a962e4dfbd01";
    private static final String TARGET_ID = "6748762d9758a962e4dfbd02";

    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final AuthService auth = mock(AuthService.class);
    private final AdminUserService service = new AdminUserService(mongo, auth);
    private User target;

    @BeforeEach
    void loginAsAdminAndPrepareAStaffAccount() {
        AuthUser admin = new AuthUser(ADMIN_ID, "admin@dineaura.vn", "Admin", Role.ADMIN, null, null);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(admin, null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

        target = new User();
        target.setId(TARGET_ID);
        target.setEmail("staff@dineaura.vn");
        target.setRole(Role.STAFF);
        target.setStatus(User.STATUS_ACTIVE);
        when(mongo.findById(TARGET_ID, User.class)).thenReturn(target);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private Document lastUpdate() {
        ArgumentCaptor<UpdateDefinition> update = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).updateFirst(any(Query.class), update.capture(), eq(User.class));
        return ((Update) update.getValue()).getUpdateObject();
    }

    // ---------- BR1-9 ----------

    @Test
    void unlockClearsTheTemporaryLockImmediately() {
        target.setFailedLoginAttempts(4);
        target.setLockedUntil(Instant.now().plusSeconds(600));

        service.unlock(TARGET_ID);

        Document body = lastUpdate();
        assertThat(((Document) body.get("$set")).get("failedLoginAttempts")).isEqualTo(0);
        assertThat(((Document) body.get("$unset")).containsKey("lockedUntil")).isTrue();
    }

    @Test
    void unlockOfAnAdminAccountOrAnUnknownIdIsRefused() {
        User otherAdmin = new User();
        otherAdmin.setId("6748762d9758a962e4dfbd03");
        otherAdmin.setRole(Role.ADMIN);
        when(mongo.findById("6748762d9758a962e4dfbd03", User.class)).thenReturn(otherAdmin);

        assertThatThrownBy(() -> service.unlock("6748762d9758a962e4dfbd03"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> service.unlock("not-an-object-id"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getErrorCode()).isEqualTo("USER_NOT_FOUND");
                });
        verify(mongo, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(User.class));
    }

    @Test
    void listedAccountShowsWhetherItIsLockedSoAdminKnowsToUnlock() {
        target.setLockedUntil(Instant.now().plusSeconds(600));

        Map<String, Object> view = service.detail(TARGET_ID);

        assertThat(view.get("locked")).isEqualTo(true);
        assertThat(view.get("lockedUntil")).isEqualTo(target.getLockedUntil());
    }

    // ---------- BR1-7, BR1-11 ----------

    @Test
    void banningAnAccountStoresStatusBannedAndRevokesItsTokens() {
        service.setStatus(TARGET_ID, "banned");

        assertThat(((Document) lastUpdate().get("$set")).get("status")).isEqualTo("banned");
        verify(auth).revokeTokens(TARGET_ID);
    }

    @Test
    void reopeningAnAccountDoesNotRevokeAnything() {
        service.setStatus(TARGET_ID, "active");

        verify(auth, never()).revokeTokens(any());
    }

    @Test
    void invalidStatusAndSelfOrAdminTargetsAreRefused() {
        assertThatThrownBy(() -> service.setStatus(TARGET_ID, "deleted"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getErrorCode()).isEqualTo("INVALID_STATUS"));

        User self = new User();
        self.setId(ADMIN_ID);
        self.setRole(Role.STAFF);
        when(mongo.findById(ADMIN_ID, User.class)).thenReturn(self);
        assertThatThrownBy(() -> service.setStatus(ADMIN_ID, "banned"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(auth, never()).revokeTokens(any());
    }
}
