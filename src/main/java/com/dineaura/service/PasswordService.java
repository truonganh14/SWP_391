package com.dineaura.service;

import com.dineaura.exception.ApiException;
import com.dineaura.model.User;
import com.dineaura.model.enums.OtpPurpose;
import com.dineaura.repository.UserRepository;
import com.dineaura.util.Emails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

/** Quen mat khau (OTP qua email), dat lai mat khau va doi mat khau khi dang dang nhap. */
@Service
@RequiredArgsConstructor
public class PasswordService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final OtpService otpService;
    private final SessionService sessionService;
    private final LoginAttemptService loginAttempts;

    /** Gui OTP dat lai mat khau. Luon tra cung mot ket qua du email co ton tai hay khong (khong lo tai khoan). */
    public void forgotPassword(String rawEmail) {
        String email = Emails.normalize(rawEmail);
        otpService.throttle("reset", email);
        userRepository.findByEmailIgnoreCase(email)
                .filter(User::accountActive)
                .ifPresent(u -> otpService.issue(email, OtpPurpose.RESET_PASSWORD));
    }

    /** Dat lai mat khau bang OTP. Thanh cong thi moi phien dang nhap cu bi thu hoi va tai khoan duoc mo khoa tam. */
    public void resetPassword(String rawEmail, String otp, String newPassword) {
        String email = Emails.normalize(rawEmail);
        otpService.verifyAndConsume(email, OtpPurpose.RESET_PASSWORD, otp);
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.badRequest("INVALID_OTP", "Ma OTP khong dung."));
        if (!user.accountActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BANNED", "Tai khoan da bi khoa.");
        }
        applyNewPassword(user, newPassword);
        user.setIsVerified(true);   // nhan duoc OTP qua email cung chung minh quyen so huu email
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);
        sessionService.revokeAllRefresh(user.getId());
    }

    /**
     * Doi mat khau (can mat khau hien tai). Cac phien khac bi dang xuat; tra ve cap token moi de phien hien tai
     * tiep tuc. Nhap sai mat khau hien tai cung tinh vao so lan khoa tam nhu khi dang nhap.
     */
    public Map<String, Object> changePassword(String userId, String currentPassword, String newPassword) {
        return changePassword(userId, currentPassword, newPassword, true);
    }

    /**
     * Nhu tren. {@code revokeAccessTokens=false}: giu nguyen access token dang dung (chi thu hoi refresh token).
     * Dung cho POST /auth/change-password: frontend hien tai khong doi access token sau khi doi mat khau, nen neu
     * thu hoi ngay thi lan goi API ke tiep (lay lai thong tin user) bi 401 va nguoi dung bi day ra trang dang nhap.
     */
    public Map<String, Object> changePassword(String userId, String currentPassword, String newPassword,
                                              boolean revokeAccessTokens) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Khong tim thay nguoi dung."));
        if (user.temporarilyLocked(Instant.now())) {
            throw loginAttempts.lockedException(user);
        }
        if (user.getPassword() == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            User updated = loginAttempts.recordFailure(userId);
            if (updated != null && updated.temporarilyLocked(Instant.now())) {
                throw loginAttempts.lockedException(updated);
            }
            // 400 (khong phai 401) de frontend khong nham la het phien dang nhap.
            throw ApiException.badRequest("INCORRECT_PASSWORD", "Mat khau hien tai khong chinh xac.");
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw ApiException.badRequest("SAME_PASSWORD", "Mat khau moi phai khac mat khau hien tai.");
        }
        applyNewPassword(user, newPassword, revokeAccessTokens);
        userRepository.save(user);
        sessionService.revokeAllRefresh(userId);
        return sessionService.issueTokens(user);
    }

    /** Dat mat khau moi, bo co "doi mat khau lan dau" va vo hieu hoa moi token da cap truoc bay gio. */
    private void applyNewPassword(User user, String newPassword) {
        applyNewPassword(user, newPassword, true);
    }

    private void applyNewPassword(User user, String newPassword, boolean revokeAccessTokens) {
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setIsFirstLogin(false);
        if (revokeAccessTokens) {
            user.setTokensValidAfter(Instant.now());
        }
    }
}
