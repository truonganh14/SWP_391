package com.dineaura.auth;

import com.dineaura.auth.otp.OtpPurpose;
import com.dineaura.auth.otp.OtpService;
import com.dineaura.common.ApiException;
import com.dineaura.security.JwtService;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import com.dineaura.user.dto.UserResponse;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * WF1 - Dang ky (OTP), dang nhap (khoa tam khi sai nhieu lan), refresh, dang xuat,
 * quen / dat lai / doi mat khau.
 */
@Service
@RequiredArgsConstructor
public class AuthService {
    static final int MAX_FAILED_LOGINS = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final UserRepository users;
    private final MongoTemplate mongo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final OtpService otp;

    // ---------- Dang ky + xac thuc email ----------

    /** Tao tai khoan OWNER chua xac thuc va gui OTP. Gui mail loi thi xoa tai khoan vua tao. */
    public UserResponse signup(String rawEmail, String password, String name) {
        String email = normalize(rawEmail);
        users.ensureIndexes();
        User existing = users.findByEmailIgnoreCase(email).orElse(null);
        if (existing != null) {
            if (existing.getIsVerified()) throw ApiException.conflict("EMAIL_EXISTS", "Email da duoc su dung.");
            // Khong ghi de mat khau cua tai khoan chua xac thuc (tranh chiem email nguoi khac): gui lai ma.
            resendVerification(email);
            throw ApiException.conflict("EMAIL_NOT_VERIFIED",
                    "Email da dang ky nhung chua xac thuc. Ma xac thuc da duoc gui toi email nay.");
        }
        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));
        user.setName(name == null || name.isBlank() ? email.substring(0, email.indexOf('@')) : name.trim());
        user.setRole(Role.OWNER);
        user.setIsVerified(false);
        try {
            user = users.save(user);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("EMAIL_EXISTS", "Email da duoc su dung.");
        }
        try {
            otp.throttle(OtpPurpose.VERIFY_EMAIL, email);
            otp.issue(email, OtpPurpose.VERIFY_EMAIL);
        } catch (RuntimeException e) {
            users.deleteById(user.getId());
            throw e;
        }
        return UserResponse.from(user);
    }

    public UserResponse verifyEmail(String rawEmail, String code, String captchaId, String captchaAnswer) {
        String email = normalize(rawEmail);
        otp.verifyAndConsume(email, OtpPurpose.VERIFY_EMAIL, code, captchaId, captchaAnswer);
        User user = mongo.findAndModify(query(where("email").is(email)),
                Update.update("isVerified", true).currentDate("updatedAt"),
                FindAndModifyOptions.options().returnNew(true), User.class);
        if (user == null) throw ApiException.badRequest("INVALID_OTP", "Ma OTP khong dung.");
        return UserResponse.from(user);
    }

    /** Luon tra thanh cong nhu nhau, du email co ton tai hay khong (khong lo tai khoan). */
    public void resendVerification(String rawEmail) {
        String email = normalize(rawEmail);
        otp.throttle(OtpPurpose.VERIFY_EMAIL, email);
        users.findByEmailIgnoreCase(email)
                .filter(u -> !u.getIsVerified() && u.accountActive())
                .ifPresent(u -> otp.issue(email, OtpPurpose.VERIFY_EMAIL));
    }

    // ---------- Dang nhap / refresh / dang xuat ----------

    public Map<String, Object> login(String rawEmail, String password) {
        User user = users.findByEmailIgnoreCase(normalize(rawEmail))
                .orElseThrow(() -> ApiException.unauthorized("INVALID_CREDENTIALS", "Email hoac mat khau khong dung."));
        if (user.temporarilyLocked()) throw locked(user.getLockedUntil());
        if (user.getPassword() == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw wrongPassword(user.getId());
        }
        if (!user.getIsVerified()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_VERIFIED", "Tai khoan chua xac thuc email.");
        }
        requireActive(user);
        mongo.updateFirst(query(where("id").is(user.getId())), new Update()
                .set("failedLoginAttempts", 0).unset("lockedUntil").set("lastLoginAt", Instant.now()), User.class);
        Map<String, Object> body = tokens(user);
        body.put("isFirstLogin", user.getIsFirstLogin());
        body.put("user", UserResponse.from(user));
        return body;
    }

    public Map<String, Object> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw ApiException.unauthorized("REFRESH_TOKEN_REQUIRED", "Thieu refresh token.");
        }
        Claims claims = jwtService.parse(refreshToken, JwtService.TYPE_REFRESH);
        User user = users.findById(claims.getSubject())
                .orElseThrow(() -> ApiException.unauthorized("USER_NOT_FOUND", "Tai khoan khong ton tai."));
        requireActive(user);
        if (user.tokenRevoked(JwtService.issuedAt(claims))) {
            throw ApiException.unauthorized("TOKEN_REVOKED", "Phien dang nhap da ket thuc. Vui long dang nhap lai.");
        }
        return tokens(user);
    }

    // ---------- Mat khau ----------

    public void forgotPassword(String rawEmail) {
        String email = normalize(rawEmail);
        otp.throttle(OtpPurpose.RESET_PASSWORD, email);
        users.findByEmailIgnoreCase(email)
                .filter(User::accountActive)
                .ifPresent(u -> otp.issue(email, OtpPurpose.RESET_PASSWORD));
    }

    /** Dat lai mat khau bang OTP: mo khoa tam, danh dau da xac thuc email, dang xuat moi phien cu. */
    public void resetPassword(String rawEmail, String code, String newPassword, String captchaId, String captchaAnswer) {
        String email = normalize(rawEmail);
        otp.verifyAndConsume(email, OtpPurpose.RESET_PASSWORD, code, captchaId, captchaAnswer);
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.badRequest("INVALID_OTP", "Ma OTP khong dung."));
        requireActive(user);
        mongo.updateFirst(query(where("id").is(user.getId())), passwordUpdate(newPassword)
                .set("isVerified", true).set("failedLoginAttempts", 0).unset("lockedUntil"), User.class);
    }

    /** Doi mat khau khi dang dang nhap. Tra cap token moi vi token cu bi thu hoi. */
    public Map<String, Object> changePassword(String userId, String currentPassword, String newPassword) {
        User user = users.findById(userId)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Khong tim thay nguoi dung."));
        if (user.temporarilyLocked()) throw locked(user.getLockedUntil());
        if (user.getPassword() == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            ApiException e = wrongPassword(userId);
            // 400 thay vi 401 de frontend khong tuong la het phien dang nhap.
            throw e.getStatus() == HttpStatus.UNAUTHORIZED
                    ? ApiException.badRequest("INCORRECT_PASSWORD", "Mat khau hien tai khong dung.") : e;
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw ApiException.badRequest("SAME_PASSWORD", "Mat khau moi phai khac mat khau hien tai.");
        }
        mongo.updateFirst(query(where("id").is(userId)), passwordUpdate(newPassword), User.class);
        return tokens(user);
    }

    // ---------- Dung chung ----------

    /** Vo hieu moi token da cap cho tai khoan (dang xuat, admin khoa tai khoan). */
    public void revokeTokens(String userId) {
        mongo.updateFirst(query(where("id").is(userId)),
                Update.update("tokensValidAfter", Instant.now()), User.class);
    }

    private Update passwordUpdate(String newPassword) {
        return Update.update("password", passwordEncoder.encode(newPassword))
                .set("isFirstLogin", false)
                .set("tokensValidAfter", Instant.now())
                .currentDate("updatedAt");
    }

    /** Tang bo dem sai NGUYEN TU; dat nguong thi khoa tam. */
    private ApiException wrongPassword(String userId) {
        User updated = mongo.findAndModify(query(where("id").is(userId)), new Update().inc("failedLoginAttempts", 1),
                FindAndModifyOptions.options().returnNew(true), User.class);
        int failed = updated == null ? 0 : updated.getFailedLoginAttempts();
        if (failed >= MAX_FAILED_LOGINS) {
            Instant until = Instant.now().plus(LOCK_DURATION);
            mongo.updateFirst(query(where("id").is(userId)),
                    Update.update("lockedUntil", until).set("failedLoginAttempts", 0), User.class);
            return locked(until);
        }
        return ApiException.unauthorized("INVALID_CREDENTIALS", "Email hoac mat khau khong dung. Con "
                + (MAX_FAILED_LOGINS - failed) + " lan thu truoc khi tai khoan bi khoa tam.");
    }

    private Map<String, Object> tokens(User user) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("accessToken", jwtService.accessToken(user));
        body.put("refreshToken", jwtService.refreshToken(user));
        return body;
    }

    private static void requireActive(User user) {
        if (!user.accountActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BANNED", "Tai khoan da bi khoa.");
        }
    }

    private static ApiException locked(Instant until) {
        long minutes = Math.max(1, (Duration.between(Instant.now(), until).toSeconds() + 59) / 60);
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_TEMPORARILY_LOCKED",
                "Tai khoan tam bi khoa vi nhap sai mat khau nhieu lan. Thu lai sau " + minutes + " phut.");
    }

    static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
