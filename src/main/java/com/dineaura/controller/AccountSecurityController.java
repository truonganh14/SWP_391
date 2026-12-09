package com.dineaura.controller;

import com.dineaura.dto.request.ChangePasswordRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.ratelimit.RateLimit;
import com.dineaura.security.AuthUser;
import com.dineaura.service.PasswordService;
import com.dineaura.service.SessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Bao mat tai khoan cua nguoi dang dang nhap: doi mat khau, dang xuat moi noi. */
@Tag(name = "Account security")
@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class AccountSecurityController {
    private final PasswordService passwordService;
    private final SessionService sessionService;

    @Operation(summary = "Change my password. Other sessions are signed out; fresh tokens are returned")
    @RateLimit(limit = 10, windowSeconds = 600)
    @PutMapping("/password")
    public ResponseEntity<Map<String, Object>> changePassword(@AuthenticationPrincipal AuthUser me,
                                                              @Valid @RequestBody ChangePasswordRequest req) {
        Map<String, Object> tokens = passwordService.changePassword(me.id(), req.currentPassword(), req.newPassword());
        return AuthController.withTokensOnTop(tokens, "Doi mat khau thanh cong.");
    }

    @Operation(summary = "Sign out everywhere: revokes every refresh token and invalidates issued access tokens")
    @DeleteMapping("/sessions")
    public ResponseEntity<Map<String, Object>> signOutEverywhere(@AuthenticationPrincipal AuthUser me) {
        sessionService.terminateAll(me.id());
        return ApiResponse.message("Da dang xuat khoi tat ca thiet bi.");
    }
}
