package com.dineaura.controller;

import com.dineaura.dto.request.ChangePasswordRequest;
import com.dineaura.dto.request.EmailRequest;
import com.dineaura.dto.request.GoogleLoginRequest;
import com.dineaura.dto.request.LoginRequest;
import com.dineaura.dto.request.RefreshRequest;
import com.dineaura.dto.request.ResetPasswordRequest;
import com.dineaura.dto.request.SignupRequest;
import com.dineaura.dto.request.VerifyEmailRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.ratelimit.RateLimit;
import com.dineaura.security.AuthUser;
import com.dineaura.service.AuthService;
import com.dineaura.service.CaptchaService;
import com.dineaura.service.GoogleAuthService;
import com.dineaura.service.PasswordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Cac API xac thuc. Hau het cong khai (khong can token); API nhay cam deu co @RateLimit theo IP. */
@Tag(name = "Auth")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final PasswordService passwordService;
    private final CaptchaService captchaService;
    private final GoogleAuthService googleAuthService;

    @Operation(summary = "Signup: creates an unverified OWNER and emails a 6-digit OTP plus a verification link")
    @RateLimit(limit = 10, windowSeconds = 600)
    @PostMapping("/signup")
    public ResponseEntity<Map<String, Object>> signup(@Valid @RequestBody SignupRequest req) {
        return ApiResponse.of(HttpStatus.CREATED,
                "Dang ky thanh cong. Vui long kiem tra email de xac thuc tai khoan.",
                authService.signup(req.email(), req.password(), req.name()));
    }

    @Operation(summary = "Verify email with the OTP sent at signup")
    @RateLimit(limit = 10, windowSeconds = 600)
    @PostMapping("/verify-email")
    public ResponseEntity<Map<String, Object>> verifyEmail(@Valid @RequestBody VerifyEmailRequest req) {
        return ApiResponse.ok(authService.verifyEmail(req.email(), req.otp()), "Xac thuc email thanh cong.");
    }

    @Operation(summary = "Verify email from the link in the email (POST /auth/verify?token=...)")
    @RateLimit(limit = 10, windowSeconds = 600)
    @PostMapping("/verify")
    public ResponseEntity<Map<String, Object>> verifyByLink(@RequestParam(required = false) String token) {
        return ApiResponse.ok(authService.verifyByLinkToken(token),
                "Xac thuc email thanh cong! Ban co the dang nhap ngay.");
    }

    @Operation(summary = "Resend the verification email (always answers the same, whether or not the email exists)")
    @RateLimit(limit = 5, windowSeconds = 600)
    @PostMapping({"/resend-otp", "/resend-verify-email"})
    public ResponseEntity<Map<String, Object>> resendOtp(@Valid @RequestBody EmailRequest req) {
        authService.resendVerification(req.email());
        return ApiResponse.message("Neu email hop le, email xac thuc moi da duoc gui.");
    }

    @Operation(summary = "Login (locks the account for a while after too many wrong passwords)")
    @RateLimit(limit = 10, windowSeconds = 60)
    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest req) {
        return withTokensOnTop(authService.login(req.email(), req.password(), req.captchaId(), req.captchaAnswer()),
                "Dang nhap thanh cong.");
    }

    @Operation(summary = "New captcha image (data URI) {captchaId, image, expiresInSeconds}. Needed by /auth/login after too many wrong passwords")
    @RateLimit(limit = 30, windowSeconds = 60)
    @GetMapping("/captcha")
    public ResponseEntity<Map<String, Object>> captcha() {
        CaptchaService.Challenge challenge = captchaService.issue();
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("captchaId", challenge.captchaId());
        data.put("image", challenge.image());
        data.put("expiresInSeconds", challenge.expiresInSeconds());
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(ApiResponse.body(HttpStatus.OK, "Success", data));
    }

    @Operation(summary = "Google sign-in config {enabled, clientId}: the frontend builds the Google consent URL from it")
    @GetMapping("/google/config")
    public ResponseEntity<Map<String, Object>> googleConfig() {
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(ApiResponse.body(HttpStatus.OK, "Success", googleAuthService.config()));
    }

    @Operation(summary = "Sign in / sign up with Google: exchanges the authorization code {code, redirectUri}; answers like /auth/login")
    @RateLimit(limit = 10, windowSeconds = 60)
    @PostMapping("/google")
    public ResponseEntity<Map<String, Object>> google(@Valid @RequestBody GoogleLoginRequest req) {
        return withTokensOnTop(googleAuthService.login(req.code(), req.redirectUri()), "Dang nhap Google thanh cong.");
    }

    @Operation(summary = "Refresh Access Token (rotates the refresh token). Token in body {refreshToken} or in the refreshToken cookie")
    @RateLimit(limit = 60, windowSeconds = 60)
    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> refresh(@RequestBody(required = false) RefreshRequest req,
                                                       @CookieValue(name = "refreshToken", required = false) String cookieToken) {
        return withTokensOnTop(authService.refresh(refreshTokenOf(req, cookieToken)), "Success");
    }

    @Operation(summary = "Logout: revokes the given refresh token (body {refreshToken} or refreshToken cookie; always 204)")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshRequest req,
                                       @CookieValue(name = "refreshToken", required = false) String cookieToken) {
        authService.logout(refreshTokenOf(req, cookieToken));
        return ResponseEntity.noContent().build();
    }

    /** Body {refreshToken} la hop dong moi; cookie refreshToken la hop dong cu cua backend Express (frontend cu gui kieu do). */
    static String refreshTokenOf(RefreshRequest req, String cookieToken) {
        String fromBody = req == null ? null : req.refreshToken();
        return fromBody != null && !fromBody.isBlank() ? fromBody : cookieToken;
    }

    @Operation(summary = "Forgot password: emails a reset OTP (always answers the same)")
    @RateLimit(limit = 5, windowSeconds = 600)
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, Object>> forgotPassword(@Valid @RequestBody EmailRequest req) {
        passwordService.forgotPassword(req.email());
        return ApiResponse.message("Neu email hop le, ma OTP dat lai mat khau da duoc gui.");
    }

    @Operation(summary = "Reset password with the OTP from the forgot-password email")
    @RateLimit(limit = 10, windowSeconds = 600)
    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, Object>> resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        passwordService.resetPassword(req.email(), req.otp(), req.newPassword());
        return ApiResponse.message("Dat lai mat khau thanh cong. Vui long dang nhap lai.");
    }

    @Operation(summary = "Change password (needs a token). Body {oldPassword, newPassword}; the current access token stays valid")
    @RateLimit(limit = 10, windowSeconds = 600)
    @PostMapping("/change-password")
    public ResponseEntity<Map<String, Object>> changePassword(@AuthenticationPrincipal AuthUser me,
                                                              @Valid @RequestBody ChangePasswordRequest req) {
        Map<String, Object> tokens = passwordService.changePassword(me.id(), req.currentPassword(),
                req.newPassword(), false);
        return withTokensOnTop(tokens, "Doi mat khau thanh cong.");
    }

    /** Frontend doc body.accessToken o cap ngoai cung, nen dat token ca o ngoai lan trong data. */
    static ResponseEntity<Map<String, Object>> withTokensOnTop(Map<String, Object> data, String message) {
        Map<String, Object> body = ApiResponse.body(HttpStatus.OK, message, data);
        body.putAll(data);
        return ResponseEntity.ok(body);
    }
}
