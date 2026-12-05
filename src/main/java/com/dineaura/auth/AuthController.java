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
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Account created")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid input")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email already registered")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "Database unavailable")
    @PostMapping("/signup")
    public ResponseEntity<Map<String, Object>> signup(@Valid @RequestBody SignupRequest req) {
        return ApiResponse.of(HttpStatus.CREATED, "Dang ky thanh cong.",
                authService.signup(req.email(), req.password(), req.name()));
    }

    @Operation(summary = "Login")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tokens issued")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid input")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Incorrect password")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Account unavailable")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Account not found")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "Database unavailable")
    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest req) {
        return withTokensOnTop(authService.login(req.email(), req.password()), "Dang nhap thanh cong.");
    }

    @Operation(summary = "Refresh Access Token")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tokens issued")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid input")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid refresh token")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Account unavailable")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "Database unavailable")
    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> refresh(@RequestBody RefreshRequest req) {
        return withTokensOnTop(authService.refresh(req.refreshToken()), "Success");
    }

    @Operation(summary = "Logout")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "No content", content = @io.swagger.v3.oas.annotations.media.Content)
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
