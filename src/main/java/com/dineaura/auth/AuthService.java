package com.dineaura.auth;

import com.dineaura.common.ApiException;
import com.dineaura.security.JwtService;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import com.dineaura.user.dto.UserResponse;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    /** Dang ky tai khoan chu nha hang (OWNER). Base project: xac thuc luon, chua gui email. */
    public UserResponse signup(String rawEmail, String password, String name) {
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        userRepository.ensureIndexes();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_EXISTS", "Email da duoc su dung.");
        }
        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));
        user.setName(name == null || name.isBlank() ? email.substring(0, email.indexOf('@')) : name.trim());
        user.setRole(Role.OWNER);
        user.setIsVerified(true);
        try {
            return UserResponse.from(userRepository.save(user));
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("EMAIL_EXISTS", "Email da duoc su dung.");
        }
    }

    /** Ma loi (errorCode) giong backend cu de trang dang nhap cua frontend hien dung thong bao. */
    public Map<String, Object> login(String rawEmail, String password) {
        User user = userRepository.findByEmailIgnoreCase(rawEmail.trim())
                .orElseThrow(() -> ApiException.notFound("EMAIL_NOT_FOUND", "Email chua duoc dang ky."));
        if (user.getPassword() == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw ApiException.unauthorized("INCORRECT_PASSWORD", "Mat khau khong chinh xac.");
        }
        if (!user.getIsVerified()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_VERIFIED", "Tai khoan chua xac thuc email.");
        }
        if (!user.accountActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BANNED", "Tai khoan da bi khoa.");
        }
        Map<String, Object> body = tokens(user);
        body.put("isFirstLogin", user.getIsFirstLogin());
        body.put("user", UserResponse.from(user));
        return body;
    }

    /** Refresh token dang stateless (chua luu DB): don gian, nhung chua thu hoi duoc khi logout. */
    public Map<String, Object> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw ApiException.unauthorized("REFRESH_TOKEN_REQUIRED", "Thieu refresh token.");
        }
        Claims claims = jwtService.parse(refreshToken, JwtService.TYPE_REFRESH);
        User user = userRepository.findById(claims.getSubject())
                .orElseThrow(() -> ApiException.unauthorized("USER_NOT_FOUND", "Tai khoan khong ton tai."));
        if (!user.accountActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BANNED", "Tai khoan da bi khoa.");
        }
        return tokens(user);
    }

    private Map<String, Object> tokens(User user) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("accessToken", jwtService.accessToken(user));
        body.put("refreshToken", jwtService.refreshToken(user));
        return body;
    }
}
