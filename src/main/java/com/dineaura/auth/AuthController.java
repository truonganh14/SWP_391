package com.dineaura.auth;

import com.dineaura.auth.dto.LoginRequest;
import com.dineaura.auth.dto.RefreshRequest;
import com.dineaura.auth.dto.SignupRequest;
import com.dineaura.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "Auth")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;

    @Operation(summary = "Signup")
    @PostMapping("/signup")
    public ResponseEntity<Map<String, Object>> signup(@Valid @RequestBody SignupRequest req) {
        return ApiResponse.of(HttpStatus.CREATED, "Dang ky thanh cong.",
                authService.signup(req.email(), req.password(), req.name()));
    }

    @Operation(summary = "Login")
    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest req) {
        return withTokensOnTop(authService.login(req.email(), req.password()), "Dang nhap thanh cong.");
    }

    @Operation(summary = "Refresh Access Token")
    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> refresh(@RequestBody RefreshRequest req) {
        return withTokensOnTop(authService.refresh(req.refreshToken()), "Success");
    }

    @Operation(summary = "Logout")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        // Token stateless: client tu xoa token. Muon thu hoi token thi luu refresh token vao DB.
        return ResponseEntity.noContent().build();
    }

    /** Frontend doc body.accessToken o cap ngoai cung, nen dat token ca o ngoai lan trong data. */
    private ResponseEntity<Map<String, Object>> withTokensOnTop(Map<String, Object> data, String message) {
        Map<String, Object> body = ApiResponse.body(HttpStatus.OK, message, data);
        body.putAll(data);
        return ResponseEntity.ok(body);
    }
}
