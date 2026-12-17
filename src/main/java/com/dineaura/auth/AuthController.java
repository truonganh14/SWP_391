package com.dineaura.auth;

import com.dineaura.auth.captcha.CaptchaService;
import com.dineaura.auth.dto.AuthRequests;
import com.dineaura.common.ApiException;
import com.dineaura.common.ApiResponse;
import com.dineaura.ratelimit.RateLimit;
import com.dineaura.security.CurrentUser;
import com.dineaura.security.JwtService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF1 - API xac thuc. Cac route /auth/** khong can dang nhap; doi mat khau thi can. */
@Tag(name = "Auth")
@RestController
@RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;
    private final CaptchaService captcha;
    private final JwtService jwtService;

    @Operation(summary = "Dang ky chu nha hang, gui OTP xac thuc email")
    @RateLimit(limit = 10, windowSeconds = 3600)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Created")
    @PostMapping("/auth/signup")
    public ResponseEntity<Map<String, Object>> signup(@Valid @RequestBody AuthRequests.Signup req) {
        return ApiResponse.of(HttpStatus.CREATED, "Dang ky thanh cong. Hay nhap ma OTP da gui toi email.",
                auth.signup(req.email(), req.password(), req.name()));
    }

    @Operation(summary = "Xac thuc email bang OTP")
    @RateLimit(limit = 20, windowSeconds = 600)
    @PostMapping("/auth/verify-email")
    public ResponseEntity<Map<String, Object>> verifyEmail(@Valid @RequestBody AuthRequests.VerifyEmail req) {
        return ApiResponse.ok(auth.verifyEmail(req.email(), req.otp(), req.captchaId(), req.captchaAnswer()), "Xac thuc email thanh cong.");
    }

    @Operation(summary = "Lay captcha moi", description = "Dung khi API OTP tra CAPTCHA_REQUIRED. Anh PNG (data URL), dung 1 lan, het han sau 2 phut.")
    @RateLimit(limit = 30, windowSeconds = 300)
    @GetMapping("/auth/captcha")
    public ResponseEntity<Map<String, Object>> captcha() {
        return ApiResponse.ok(captcha.generate());
    }

    @Operation(summary = "Gui lai OTP xac thuc email")
    @RateLimit(limit = 10, windowSeconds = 3600)
    @PostMapping("/auth/resend-verify-email")
    public ResponseEntity<Map<String, Object>> resendVerify(@Valid @RequestBody AuthRequests.EmailOnly req) {
        auth.resendVerification(req.email());
        return ApiResponse.message("Neu email chua xac thuc, ma OTP moi da duoc gui.");
    }

    @Operation(summary = "Dang nhap")
    @RateLimit(limit = 20, windowSeconds = 300)
    @PostMapping("/auth/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody AuthRequests.Login req) {
        return withTokensOnTop(auth.login(req.email(), req.password()), "Dang nhap thanh cong.");
    }

    @Operation(summary = "Lay access token moi bang refresh token")
    @RateLimit(limit = 60, windowSeconds = 300)
    @PostMapping("/auth/refresh")
    public ResponseEntity<Map<String, Object>> refresh(@RequestBody AuthRequests.Refresh req) {
        return withTokensOnTop(auth.refresh(req.refreshToken()), "Success");
    }

    @Operation(summary = "Dang xuat (thu hoi moi token cua tai khoan)")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "No content",
            content = @io.swagger.v3.oas.annotations.media.Content)
    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String header) {
        // /auth/** khong qua JwtAuthFilter nen tu doc token. Token sai / het han thi coi nhu da dang xuat.
        if (header != null && header.startsWith("Bearer ")) {
            try {
                auth.revokeTokens(jwtService.parse(header.substring(7).trim(), JwtService.TYPE_ACCESS).getSubject());
            } catch (ApiException ignored) {
                // token khong hop le: khong co gi de thu hoi
            }
        }
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Quen mat khau: gui OTP dat lai")
    @RateLimit(limit = 10, windowSeconds = 3600)
    @PostMapping("/auth/forgot-password")
    public ResponseEntity<Map<String, Object>> forgot(@Valid @RequestBody AuthRequests.EmailOnly req) {
        auth.forgotPassword(req.email());
        return ApiResponse.message("Neu email ton tai, ma OTP dat lai mat khau da duoc gui.");
    }

    @Operation(summary = "Dat lai mat khau bang OTP")
    @RateLimit(limit = 20, windowSeconds = 600)
    @PostMapping("/auth/reset-password")
    public ResponseEntity<Map<String, Object>> reset(@Valid @RequestBody AuthRequests.ResetPassword req) {
        auth.resetPassword(req.email(), req.otp(), req.newPassword(), req.captchaId(), req.captchaAnswer());
        return ApiResponse.message("Dat lai mat khau thanh cong. Hay dang nhap lai.");
    }

    @Operation(summary = "Doi mat khau (tra cap token moi)", security = @SecurityRequirement(name = "bearerAuth"))
    @RateLimit(limit = 10, windowSeconds = 600)
    @PutMapping("/api/users/me/password")
    public ResponseEntity<Map<String, Object>> changePassword(@Valid @RequestBody AuthRequests.ChangePassword req) {
        return withTokensOnTop(auth.changePassword(CurrentUser.require().id(), req.currentPassword(),
                req.newPassword()), "Doi mat khau thanh cong.");
    }

    /** Frontend doc body.accessToken o cap ngoai cung, nen dat token ca o ngoai lan trong data. */
    private static ResponseEntity<Map<String, Object>> withTokensOnTop(Map<String, Object> data, String message) {
        Map<String, Object> body = ApiResponse.body(HttpStatus.OK, message, data);
        body.putAll(data);
        return ResponseEntity.ok(body);
    }
}
