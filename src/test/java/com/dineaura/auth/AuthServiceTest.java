package com.dineaura.auth;

import com.dineaura.auth.otp.OtpPurpose;
import com.dineaura.auth.otp.OtpService;
import com.dineaura.common.ApiException;
import com.dineaura.config.AppProperties;
import com.dineaura.security.JwtService;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.core.query.UpdateDefinition;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * SPEC WF1: BR1-6/7 (dang nhap bi tu choi), BR1-8 (khoa 15 phut sau 5 lan sai), BR1-11 (thu hoi token),
 * BR1-12 (email trung), BR1-13 (khong lo email), BR1-14 (gui mail loi thi huy dang ky).
 */
class AuthServiceTest {
    private static final String ID = "6748762d9758a962e4dfbd81";
    private static final String EMAIL = "owner@dineaura.vn";
    private static final String PASSWORD = "Password1";

    private final UserRepository users = mock(UserRepository.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final JwtService jwt = new JwtService(new AppProperties(
            new AppProperties.Jwt("0123456789abcdef0123456789abcdef", Duration.ofHours(24), Duration.ofDays(30)),
            new AppProperties.Cors(List.of())));
    private final OtpService otp = mock(OtpService.class);
    private final AuthService service = new AuthService(users, mongo, encoder, jwt, otp);

    private User user;

    @BeforeEach
    void givenVerifiedActiveOwner() {
        user = new User();
        user.setId(ID);
        user.setEmail(EMAIL);
        user.setName("Owner");
        user.setRole(Role.OWNER);
        user.setStatus(User.STATUS_ACTIVE);
        user.setIsVerified(true);
        user.setPassword(encoder.encode(PASSWORD));
        when(users.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(users.findById(ID)).thenReturn(Optional.of(user));
    }

    /** Gia lap MongoDB cho bo dem sai: tang NGUYEN TU roi tra ban moi; updateFirst ap $set / $unset len user. */
    private void fakeUserCollection() {
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(User.class)))
                .thenAnswer(inv -> {
                    user.setFailedLoginAttempts(user.getFailedLoginAttempts() + 1);
                    return user;
                });
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(User.class))).thenAnswer(inv -> {
            Document body = ((Update) inv.getArgument(1)).getUpdateObject();
            Document set = (Document) body.get("$set");
            if (set != null && set.containsKey("lockedUntil")) user.setLockedUntil((Instant) set.get("lockedUntil"));
            if (set != null && set.containsKey("failedLoginAttempts")) {
                user.setFailedLoginAttempts((Integer) set.get("failedLoginAttempts"));
            }
            if (body.containsKey("$unset") && ((Document) body.get("$unset")).containsKey("lockedUntil")) {
                user.setLockedUntil(null);
            }
            return null;
        });
    }

    private Document lastSet() {
        ArgumentCaptor<UpdateDefinition> update = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).updateFirst(any(Query.class), update.capture(), eq(User.class));
        return (Document) ((Update) update.getValue()).getUpdateObject().get("$set");
    }

    private static void assertApi(Throwable t, HttpStatus status, String errorCode) {
        assertThat(t).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(status);
            assertThat(e.getErrorCode()).isEqualTo(errorCode);
        });
    }

    // ---------- BR1-6, BR1-7 ----------

    @Test
    void unverifiedAccountCannotLogInEvenWithTheRightPassword() {
        // AC1-1
        user.setIsVerified(false);

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .satisfies(t -> assertApi(t, HttpStatus.FORBIDDEN, "ACCOUNT_NOT_VERIFIED"));
    }

    @Test
    void accountBannedByAdminCannotLogIn() {
        user.setStatus(User.STATUS_BANNED);

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .satisfies(t -> assertApi(t, HttpStatus.FORBIDDEN, "ACCOUNT_BANNED"));
    }

    @Test
    void bannedAccountCannotRefreshItsToken() {
        String refresh = jwt.refreshToken(user);
        user.setStatus(User.STATUS_BANNED);

        assertThatThrownBy(() -> service.refresh(refresh))
                .satisfies(t -> assertApi(t, HttpStatus.FORBIDDEN, "ACCOUNT_BANNED"));
    }

    @Test
    void unknownEmailGetsTheSameErrorAsAWrongPassword() {
        when(users.findByEmailIgnoreCase("nobody@dineaura.vn")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login("nobody@dineaura.vn", PASSWORD))
                .satisfies(t -> assertApi(t, HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS"));
    }

    // ---------- BR1-8, BR1-9 ----------

    @Test
    void fifthWrongPasswordLocksTheAccountForFifteenMinutes() {
        // AC1-2
        fakeUserCollection();

        for (int remaining = 4; remaining >= 1; remaining--) {
            int left = remaining;
            assertThatThrownBy(() -> service.login(EMAIL, "Wrong-pass1"))
                    .satisfies(t -> assertApi(t, HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS"))
                    .hasMessageContaining("Con " + left + " lan");
        }
        Instant before = Instant.now();
        assertThatThrownBy(() -> service.login(EMAIL, "Wrong-pass1"))
                .satisfies(t -> assertApi(t, HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_TEMPORARILY_LOCKED"));

        assertThat(user.getLockedUntil()).isBetween(before.plus(Duration.ofMinutes(15)).minusSeconds(5),
                Instant.now().plus(Duration.ofMinutes(15)).plusSeconds(5));
        assertThat(user.getFailedLoginAttempts()).isZero();

        // Trong 15 phut, dung mat khau van bi tu choi va khong cap token.
        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .satisfies(t -> assertApi(t, HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_TEMPORARILY_LOCKED"));
    }

    @Test
    void loginAfterTheLockExpiresSucceedsAndClearsTheCounter() {
        fakeUserCollection();
        user.setFailedLoginAttempts(3);
        user.setLockedUntil(Instant.now().minusSeconds(1));

        Map<String, Object> body = service.login(EMAIL, PASSWORD);

        assertThat(body).containsKeys("accessToken", "refreshToken", "user", "isFirstLogin");
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void lockedAccountDoesNotCountFurtherFailures() {
        user.setLockedUntil(Instant.now().plus(Duration.ofMinutes(10)));

        assertThatThrownBy(() -> service.login(EMAIL, "Wrong-pass1"))
                .satisfies(t -> assertApi(t, HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_TEMPORARILY_LOCKED"));
        verify(mongo, never()).findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(User.class));
    }

    // ---------- BR1-11 ----------

    @Test
    void tokensIssuedBeforeAPasswordChangeCanNoLongerBeRefreshed() {
        // AC1-4 (muc dich dich vu; JwtAuthFilterTest kiem tra phia access token)
        String refresh = jwt.refreshToken(user);
        user.setTokensValidAfter(Instant.now().plusSeconds(5));

        assertThatThrownBy(() -> service.refresh(refresh))
                .satisfies(t -> assertApi(t, HttpStatus.UNAUTHORIZED, "TOKEN_REVOKED"));
    }

    @Test
    void refreshWithAValidTokenIssuesANewPair() {
        Map<String, Object> body = service.refresh(jwt.refreshToken(user));

        assertThat(body).containsKeys("accessToken", "refreshToken");
    }

    @Test
    void anAccessTokenCannotBeUsedAsARefreshToken() {
        assertThatThrownBy(() -> service.refresh(jwt.accessToken(user)))
                .satisfies(t -> assertApi(t, HttpStatus.UNAUTHORIZED, "INVALID_TOKEN"));
    }

    @Test
    void changingThePasswordRevokesOldTokensAndReturnsNewOnes() {
        Map<String, Object> body = service.changePassword(ID, PASSWORD, "NewPassword2");

        Document set = lastSet();
        assertThat(set.get("tokensValidAfter")).isInstanceOf(Instant.class);
        assertThat(set.get("isFirstLogin")).isEqualTo(false);
        assertThat(encoder.matches("NewPassword2", set.getString("password"))).isTrue();
        assertThat(body).containsKeys("accessToken", "refreshToken");
    }

    @Test
    void changingToTheSamePasswordOrWithAWrongCurrentOneIsRejected() {
        assertThatThrownBy(() -> service.changePassword(ID, PASSWORD, PASSWORD))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "SAME_PASSWORD"));
        // Sai mat khau hien tai tra 400 (khong phai 401) de frontend khong tuong het phien.
        assertThatThrownBy(() -> service.changePassword(ID, "Wrong-pass1", "NewPassword2"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "INCORRECT_PASSWORD"));
        verify(mongo, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(User.class));
    }

    @Test
    void resetPasswordConsumesTheOtpRevokesTokensAndUnlocksTheAccount() {
        service.resetPassword("  Owner@DineAura.vn ", "123456", "NewPassword2", "cap1", "AB3KD");

        verify(otp).verifyAndConsume(EMAIL, OtpPurpose.RESET_PASSWORD, "123456", "cap1", "AB3KD");
        ArgumentCaptor<UpdateDefinition> update = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).updateFirst(any(Query.class), update.capture(), eq(User.class));
        Document body = ((Update) update.getValue()).getUpdateObject();
        Document set = (Document) body.get("$set");
        assertThat(set.get("tokensValidAfter")).isInstanceOf(Instant.class);
        assertThat(set.get("failedLoginAttempts")).isEqualTo(0);
        assertThat(((Document) body.get("$unset")).containsKey("lockedUntil")).isTrue();
    }

    @Test
    void resetPasswordIsRefusedForABannedAccount() {
        user.setStatus(User.STATUS_BANNED);

        assertThatThrownBy(() -> service.resetPassword(EMAIL, "123456", "NewPassword2", null, null))
                .satisfies(t -> assertApi(t, HttpStatus.FORBIDDEN, "ACCOUNT_BANNED"));
        verify(mongo, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(User.class));
    }

    @Test
    void logoutStyleRevocationStampsTokensValidAfter() {
        Instant before = Instant.now().minusSeconds(1);

        service.revokeTokens(ID);

        assertThat((Instant) lastSet().get("tokensValidAfter")).isAfter(before);
    }

    // ---------- BR1-12 ----------

    @Test
    void signupWithAnEmailAlreadyVerifiedIsRejectedWithEmailExists() {
        assertThatThrownBy(() -> service.signup(EMAIL, PASSWORD, "Owner"))
                .satisfies(t -> assertApi(t, HttpStatus.CONFLICT, "EMAIL_EXISTS"));
        verify(users, never()).save(any(User.class));
    }

    @Test
    void signupLosingTheRaceOnTheUniqueIndexAlsoReportsEmailExists() {
        when(users.findByEmailIgnoreCase("new@dineaura.vn")).thenReturn(Optional.empty());
        when(users.save(any(User.class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatThrownBy(() -> service.signup("new@dineaura.vn", PASSWORD, "New"))
                .satisfies(t -> assertApi(t, HttpStatus.CONFLICT, "EMAIL_EXISTS"));
    }

    @Test
    void signupOnAnUnverifiedEmailResendsTheCodeAndNeverOverwritesThePassword() {
        user.setIsVerified(false);

        assertThatThrownBy(() -> service.signup(EMAIL, "Attacker-pass1", "Attacker"))
                .satisfies(t -> assertApi(t, HttpStatus.CONFLICT, "EMAIL_NOT_VERIFIED"));

        verify(otp).issue(EMAIL, OtpPurpose.VERIFY_EMAIL);
        verify(users, never()).save(any(User.class));
        assertThat(encoder.matches(PASSWORD, user.getPassword())).isTrue();
    }

    @Test
    void signupCreatesAnUnverifiedOwnerWithAHashedPasswordAndSendsTheOtp() {
        when(users.findByEmailIgnoreCase("new@dineaura.vn")).thenReturn(Optional.empty());
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("6748762d9758a962e4dfbd99");
            return u;
        });

        service.signup(" New@DineAura.vn ", PASSWORD, null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("new@dineaura.vn");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.OWNER);
        assertThat(saved.getValue().getIsVerified()).isFalse();
        assertThat(saved.getValue().getPassword()).isNotEqualTo(PASSWORD);
        assertThat(encoder.matches(PASSWORD, saved.getValue().getPassword())).isTrue();
        verify(otp).issue("new@dineaura.vn", OtpPurpose.VERIFY_EMAIL);
    }

    // ---------- BR1-14 ----------

    @Test
    void whenTheEmailCannotBeSentTheNewAccountIsRemoved() {
        when(users.findByEmailIgnoreCase("new@dineaura.vn")).thenReturn(Optional.empty());
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("6748762d9758a962e4dfbd99");
            return u;
        });
        doThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_SEND_FAILED", "x"))
                .when(otp).issue(eq("new@dineaura.vn"), eq(OtpPurpose.VERIFY_EMAIL));

        assertThatThrownBy(() -> service.signup("new@dineaura.vn", PASSWORD, "New"))
                .satisfies(t -> assertApi(t, HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_SEND_FAILED"));

        verify(users).deleteById("6748762d9758a962e4dfbd99");
    }

    // ---------- BR1-13 ----------

    @Test
    void forgotPasswordForAnUnknownEmailSucceedsSilentlyWithoutSendingAnything() {
        // AC1-5
        when(users.findByEmailIgnoreCase("nobody@dineaura.vn")).thenReturn(Optional.empty());

        assertThatCode(() -> service.forgotPassword("nobody@dineaura.vn")).doesNotThrowAnyException();

        verify(otp, never()).issue(anyString(), any(OtpPurpose.class));
    }

    @Test
    void forgotPasswordForABannedAccountAlsoSendsNothing() {
        user.setStatus(User.STATUS_BANNED);

        assertThatCode(() -> service.forgotPassword(EMAIL)).doesNotThrowAnyException();

        verify(otp, never()).issue(anyString(), any(OtpPurpose.class));
    }

    @Test
    void forgotPasswordForAnActiveAccountThrottlesThenSendsTheCode() {
        service.forgotPassword(EMAIL);

        verify(otp).throttle(OtpPurpose.RESET_PASSWORD, EMAIL);
        verify(otp).issue(EMAIL, OtpPurpose.RESET_PASSWORD);
    }

    @Test
    void resendVerificationNeverRevealsWhetherTheEmailExists() {
        when(users.findByEmailIgnoreCase("nobody@dineaura.vn")).thenReturn(Optional.empty());

        assertThatCode(() -> service.resendVerification("nobody@dineaura.vn")).doesNotThrowAnyException();
        // Email da xac thuc cung khong gui lai.
        assertThatCode(() -> service.resendVerification(EMAIL)).doesNotThrowAnyException();

        verify(otp, never()).issue(anyString(), any(OtpPurpose.class));
    }
}
