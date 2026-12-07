package com.dineaura.service;

import com.dineaura.dto.response.UserResponse;
import com.dineaura.exception.ApiException;
import com.dineaura.exception.TooManyRequestsException;
import com.dineaura.model.Branch;
import com.dineaura.model.Restaurant;
import com.dineaura.model.User;
import com.dineaura.model.enums.OtpPurpose;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.BranchRepository;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.repository.UserRepository;
import com.dineaura.util.Emails;
import com.dineaura.util.Ids;
import com.dineaura.util.VerificationLinks;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {
    /** Bam lai link xac thuc ngay sau khi vua xac thuc xong (vd React StrictMode goi API 2 lan) van tra thanh cong. */
    private static final Duration LINK_REPLAY_WINDOW = Duration.ofMinutes(2);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final LoginAttemptService loginAttempts;
    private final CaptchaService captchaService;
    private final OtpService otpService;
    private final RestaurantRepository restaurantRepository;
    private final BranchRepository branchRepository;

    /** Dang ky tai khoan chu nha hang (OWNER). Chua dang nhap duoc cho toi khi xac thuc email bang ma OTP. */
    public UserResponse signup(String rawEmail, String password, String name) {
        String email = Emails.normalize(rawEmail);
        User existing = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (existing != null) {
            if (existing.getIsVerified()) {
                throw ApiException.conflict("EMAIL_EXISTS", "Email da duoc su dung.");
            }
            // Khong ghi de mat khau cua tai khoan chua xac thuc: tranh nguoi khac chiem dang ky cua chu email.
            // Nhung KHONG de nguoi dung ket o day: email nay co the da dang ky tu nhung lan thu truoc (khi mail chua gui
            // duoc) nen gui lai ma xac thuc toi chinh dia chi do. Co chong gui don dap giong /auth/resend-verify-email.
            boolean resent = true;
            try {
                otpService.throttle("verify", email);
            } catch (TooManyRequestsException e) {
                resent = false;   // vua gui ma cach day it phut: ma do van dung duoc
            }
            if (resent && existing.accountActive()) {
                otpService.issueAndDeliver(email, OtpPurpose.VERIFY_EMAIL);   // gui loi thi nem EMAIL_SEND_FAILED
            }
            throw ApiException.conflict("EMAIL_NOT_VERIFIED", resent
                            ? "Email da dang ky nhung chua xac thuc. Chung toi vua gui lai ma xac thuc toi email nay."
                            : "Email da dang ky nhung chua xac thuc. Ma xac thuc vua duoc gui, hay kiem tra hop thu "
                            + "(ca muc Spam) hoac doi it phut roi yeu cau gui lai ma.")
                    .with("otpResent", resent);
        }
        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));
        user.setName(name == null || name.isBlank() ? email.substring(0, email.indexOf('@')) : name.trim());
        user.setRole(Role.OWNER);
        user.setIsVerified(false);
        try {
            user = userRepository.save(user);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("EMAIL_EXISTS", "Email da duoc su dung.");
        }
        try {
            // Gui email DONG BO de loi (Gmail tu choi, chua cau hinh email...) bao thang cho nguoi dang ky.
            otpService.issueAndDeliver(email, OtpPurpose.VERIFY_EMAIL);
        } catch (RuntimeException e) {
            // Khong co ma xac thuc nao toi tay nguoi dung -> khong de lai tai khoan "treo" (chua xac thuc, khong dang ky
            // lai duoc vi bi bao EMAIL_NOT_VERIFIED). Sua xong cau hinh email la dang ky lai binh thuong.
            userRepository.deleteById(user.getId());
            throw e;
        }
        return UserResponse.from(user);
    }

    /** Nhap dung OTP thi tai khoan duoc danh dau da xac thuc. */
    public UserResponse verifyEmail(String rawEmail, String otp) {
        String email = Emails.normalize(rawEmail);
        otpService.verifyAndConsume(email, OtpPurpose.VERIFY_EMAIL, otp);
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.badRequest("INVALID_OTP", "Ma OTP khong dung."));
        user.setIsVerified(true);
        return UserResponse.from(userRepository.save(user));
    }

    /**
     * Xac thuc tu link trong email (POST /auth/verify?token=...). Token = email + ma OTP ma hoa, nen van di qua
     * OtpService (het han, gioi han so lan thu, dung mot lan).
     */
    public UserResponse verifyByLinkToken(String token) {
        if (token == null || token.isBlank()) {
            throw ApiException.badRequest("VERIFICATION_TOKEN_REQUIRED", "Thieu token xac thuc.");
        }
        String[] parts = VerificationLinks.decode(token);
        if (parts == null) {
            throw ApiException.unauthorized("VERIFICATION_TOKEN_INVALID", "Token xac thuc khong hop le.");
        }
        User existing = userRepository.findByEmailIgnoreCase(Emails.normalize(parts[0])).orElse(null);
        if (existing != null && existing.getIsVerified() && existing.getUpdatedAt() != null
                && existing.getUpdatedAt().isAfter(Instant.now().minus(LINK_REPLAY_WINDOW))) {
            return UserResponse.from(existing);
        }
        return verifyEmail(parts[0], parts[1]);
    }

    /**
     * Gui lai OTP xac thuc. Email khong ton tai / da xac thuc van tra thanh cong nhu nhau; chong gui don dap bang
     * khoang cach toi thieu va tran so lan moi gio cho moi email. Gui khong duoc (loi Gmail / SMTP) thi bao loi ro rang
     * (EMAIL_SEND_FAILED, EMAIL_NOT_CONFIGURED) - /auth/signup von da cho biet email nao dang ky roi nen khong lo them gi.
     */
    public void resendVerification(String rawEmail) {
        String email = Emails.normalize(rawEmail);
        otpService.throttle("verify", email);
        userRepository.findByEmailIgnoreCase(email)
                .filter(u -> !u.getIsVerified() && u.accountActive())
                .ifPresent(u -> otpService.issueAndDeliver(email, OtpPurpose.VERIFY_EMAIL));
    }

    /**
     * Ma loi (errorCode) giong backend cu de trang dang nhap cua frontend hien dung thong bao. Response co them
     * "restaurant" / "branch" (frontend dung slug de vao thang dashboard) va errorCode RESTAURANT_NOT_FOUND khi
     * tai khoan chua co nha hang (frontend se chuyen sang trang tao nha hang).
     */
    public Map<String, Object> login(String rawEmail, String password, String captchaId, String captchaAnswer) {
        User user = userRepository.findByEmailIgnoreCase(Emails.normalize(rawEmail))
                .orElseThrow(() -> ApiException.notFound("EMAIL_NOT_FOUND", "Email chua duoc dang ky."));
        if (user.temporarilyLocked(Instant.now())) {
            throw loginAttempts.lockedException(user);
        }
        // Sai mat khau qua so lan cho phep: bat buoc captcha TRUOC khi dung toi mat khau, nen ke do mat khau khong the
        // thu tiep neu khong giai captcha (ke ca khi gui dung mat khau).
        if (loginAttempts.captchaRequired(user)) {
            captchaService.verifyAndConsume(captchaId, captchaAnswer);
        }
        if (user.getPassword() == null || !passwordEncoder.matches(password, user.getPassword())) {
            User updated = loginAttempts.recordFailure(user.getId());
            if (updated != null && updated.temporarilyLocked(Instant.now())) {
                throw loginAttempts.lockedException(updated);
            }
            throw ApiException.unauthorized("INCORRECT_PASSWORD", loginAttempts.wrongPasswordMessage(updated))
                    .with("captchaRequired", loginAttempts.captchaRequired(updated));
        }
        if (!user.getIsVerified()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_VERIFIED", "Tai khoan chua xac thuc email.");
        }
        if (!user.accountActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BANNED", "Tai khoan da bi khoa.");
        }
        loginAttempts.recordSuccess(user.getId());
        return sessionFor(user);
    }

    /**
     * Cap token va dung phan hoi dang nhap (dung chung cho dang nhap bang mat khau va bang Google): token, user,
     * nha hang / chi nhanh, va errorCode RESTAURANT_NOT_FOUND neu chua co nha hang.
     */
    public Map<String, Object> sessionFor(User user) {
        Map<String, Object> body = sessionService.issueTokens(user);
        body.put("isFirstLogin", user.getIsFirstLogin());
        body.put("user", UserResponse.from(user));
        Restaurant restaurant = Ids.blank(user.getRestaurantId()) ? null
                : restaurantRepository.findById(user.getRestaurantId()).orElse(null);
        Branch branch = Ids.blank(user.getBranchId()) ? null
                : branchRepository.findById(user.getBranchId()).orElse(null);
        body.put("errorCode", restaurant == null && user.getRole() != Role.ADMIN ? "RESTAURANT_NOT_FOUND" : null);
        body.put("restaurant", restaurant == null ? null : restaurantSummary(restaurant));
        body.put("branch", branch == null ? null : branchSummary(branch));
        return body;
    }

    private static Map<String, Object> restaurantSummary(Restaurant r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("_id", r.getId());
        m.put("id", r.getId());
        m.put("name", r.getName());
        m.put("slug", r.getSlug());
        m.put("logoLink", r.getLogoLink());
        m.put("status", r.getStatus());
        return m;
    }

    private static Map<String, Object> branchSummary(Branch b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("_id", b.getId());
        m.put("id", b.getId());
        m.put("name", b.getName());
        m.put("restaurantId", b.getRestaurantId());
        return m;
    }

    /** Doi refresh token lay cap token moi; token cu het tac dung ngay (xoay vong). */
    public Map<String, Object> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw ApiException.unauthorized("REFRESH_TOKEN_REQUIRED", "Thieu refresh token.");
        }
        Claims claims = sessionService.consume(refreshToken);
        User user = userRepository.findById(claims.getSubject())
                .orElseThrow(() -> ApiException.unauthorized("USER_NOT_FOUND", "Tai khoan khong ton tai."));
        if (!user.accountActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BANNED", "Tai khoan da bi khoa.");
        }
        if (user.tokenRevoked(JwtService.issuedAt(claims))) {
            throw ApiException.unauthorized("TOKEN_REVOKED", "Phien dang nhap da bi thu hoi. Vui long dang nhap lai.");
        }
        return sessionService.issueTokens(user);
    }

    /** Dang xuat: thu hoi refresh token duoc gui len (neu co). */
    public void logout(String refreshToken) {
        sessionService.revoke(refreshToken);
    }
}
