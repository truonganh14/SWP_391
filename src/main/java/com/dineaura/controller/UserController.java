package com.dineaura.controller;

import com.dineaura.dto.request.UpdateProfileRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.security.AuthUser;
import com.dineaura.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Module mau: Controller chi nhan request + tra response, logic nam o Service.
 * Muon gioi han role: them @PreAuthorize("hasAnyRole('OWNER','MANAGER')") len method.
 */
@Tag(name = "User")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @Operation(summary = "Get my profile")
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(userService.getProfile(me.id()));
    }

    @Operation(summary = "Update my profile")
    @PutMapping("/me")
    public ResponseEntity<Map<String, Object>> updateMe(@AuthenticationPrincipal AuthUser me,
                                                        @Valid @RequestBody UpdateProfileRequest req) {
        return ApiResponse.ok(userService.updateProfile(me.id(), req), "Cap nhat thong tin thanh cong.");
    }
}
