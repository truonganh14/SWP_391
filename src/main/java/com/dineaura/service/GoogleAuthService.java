package com.dineaura.service;

import com.dineaura.exception.ApiException;
import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.UserRepository;
import com.dineaura.util.Emails;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

/**
 * Dang nhap / dang ky bang Google ("Tiep tuc voi Google"). Quy tac:
 * <ul>
 *   <li>Chi nhan email Google da xac minh. Email do tro thanh tai khoan dang nhap (cung mot tai khoan voi dang ky
 *       bang email + mat khau).</li>
 *   <li>Chua co tai khoan: tao OWNER da xac thuc (khong co mat khau; neu can mat khau thi dung "Quen mat khau").</li>
 *   <li>Tai khoan da co: dang nhap vao do va lien ket ma Google. Neu tai khoan do CHUA xac thuc email (co the do
 *       nguoi khac dang ky ho bang email cua ban) thi Google chung minh ban moi la chu email, nen xac thuc luon va
 *       <b>xoa mat khau cu</b> de nguoi dang ky truoc khong con dang nhap duoc.</li>
 *   <li>Tai khoan bi khoa van bi chan. Khoa tam do nhap sai mat khau khong chan dang nhap Google (khong ai doan mat
 *       khau o day) va dang nhap Google cung khong xoa bo dem sai mat khau.</li>
 * </ul>
 */
@Slf4j
@Service
public class GoogleAuthService {
    static final String CALLBACK_PATH = "/api/auth/google/callback";

    private final GoogleOAuthClient google;
    private final UserRepository userRepository;
    private final AuthService authService;
    private final String frontendUrl;

    public GoogleAuthService(GoogleOAuthClient google, UserRepository userRepository, AuthService authService,
                             @Value("${app.frontend-url:http://localhost:3000}") String frontendUrl) {
        this.google = google;
        this.userRepository = userRepository;
        this.authService = authService;
        this.frontendUrl = frontendUrl == null ? "" : frontendUrl.trim().replaceAll("/+$", "");
    }

    /** Thong tin frontend can de bat dau dang nhap Google; {@code clientId} la gia tri cong khai. */
    public Map<String, Object> config() {
        Map<String, Object> config = new java.util.LinkedHashMap<>();
        config.put("enabled", google.isConfigured());
        config.put("clientId", google.isConfigured() ? google.clientId() : null);
        return config;
    }

    @EventListener(ApplicationReadyEvent.class)
    void announce() {
        if (google.isConfigured()) {
            log.info("Dang nhap Google: DA BAT. Trong Google Cloud (OAuth client) phai co \"Authorized redirect URI\": "
                    + "{}{}", frontendUrl, CALLBACK_PATH);
        } else {
            log.info("Dang nhap Google: CHUA BAT (thieu GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET trong .env) - nut "
                    + "\"Tiep tuc voi Google\" se bao chua duoc cau hinh.");
        }
    }

    /** Doi ma {@code code} cua Google lay tai khoan, tra ve cung dinh dang voi POST /auth/login. */
    public Map<String, Object> login(String code, String redirectUri) {
        requireHttpUri(redirectUri);
        if (!google.isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "GOOGLE_NOT_CONFIGURED",
                    "Dang nhap bang Google chua duoc cau hinh tren may chu.");
        }
        GoogleOAuthClient.Profile profile = google.profileForCode(code, redirectUri);
        if (profile.subject().isBlank() || profile.email().isBlank()) {
            log.error("Dang nhap Google: Google khong tra ve ma tai khoan hoac email (da cap scope openid email?).");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "GOOGLE_PROFILE_INVALID",
                    "Khong lay duoc email tu tai khoan Google.");
        }
        if (!profile.emailVerified()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "GOOGLE_EMAIL_NOT_VERIFIED",
                    "Email cua tai khoan Google chua duoc Google xac minh.");
        }
        String email = Emails.normalize(profile.email());
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null) {
            try {
                user = userRepository.save(newOwner(email, profile));
            } catch (DuplicateKeyException e) {
                // Hai lan dang nhap Google dau tien chay cung luc: lan kia da tao xong.
                user = userRepository.findByEmailIgnoreCase(email).orElseThrow(() -> e);
                user = link(user, profile);
            }
        } else {
            user = link(user, profile);
        }
        return authService.sessionFor(user);
    }

    private User newOwner(String email, GoogleOAuthClient.Profile profile) {
        User user = new User();
        user.setEmail(email);
        user.setName(profile.name().isBlank() ? email.substring(0, email.indexOf('@')) : profile.name().trim());
        user.setAvatar(profile.picture().isBlank() ? null : profile.picture());
        user.setGoogleId(profile.subject());
        user.setRole(Role.OWNER);
        user.setIsVerified(true);
        user.setLastLoginAt(Instant.now());
        return user;
    }

    /** Dang nhap vao tai khoan da co theo email; lien ket ma Google va xac thuc email neu chua. */
    private User link(User user, GoogleOAuthClient.Profile profile) {
        if (!user.accountActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BANNED", "Tai khoan da bi khoa.");
        }
        String linked = user.getGoogleId();
        if (linked != null && !linked.isBlank() && !linked.equals(profile.subject())) {
            throw ApiException.conflict("GOOGLE_ACCOUNT_MISMATCH",
                    "Tai khoan nay da lien ket voi mot tai khoan Google khac.");
        }
        user.setGoogleId(profile.subject());
        if (!user.getIsVerified()) {
            // Co the nguoi khac da dang ky san bang email nay cung mot mat khau cua ho: bo mat khau do.
            user.setIsVerified(true);
            user.setPassword(null);
        }
        if (user.getName() == null || user.getName().isBlank()) {
            user.setName(profile.name().isBlank() ? null : profile.name().trim());
        }
        if ((user.getAvatar() == null || user.getAvatar().isBlank()) && !profile.picture().isBlank()) {
            user.setAvatar(profile.picture());
        }
        user.setLastLoginAt(Instant.now());
        return userRepository.save(user);
    }

    private static void requireHttpUri(String redirectUri) {
        try {
            URI uri = URI.create(redirectUri == null ? "" : redirectUri.trim());
            if (uri.getHost() != null && ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) return;
        } catch (IllegalArgumentException ignored) {
            // roi xuong loi ben duoi
        }
        throw ApiException.badRequest("INVALID_REDIRECT_URI", "redirectUri khong hop le.");
    }
}
