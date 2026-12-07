package com.dineaura.security;

import com.dineaura.dto.response.ApiResponse;
import com.dineaura.exception.ApiException;
import com.dineaura.model.User;
import com.dineaura.repository.UserRepository;
import com.dineaura.service.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Doc "Authorization: Bearer <token>". Moi request nap lai user tu DB de
 * restaurantId/branchId/role/trang thai luon moi nhat.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        // API khach dung token guest rieng (GuestAuthInterceptor), khong phai access token nhan vien.
        if (header == null || !header.startsWith("Bearer ") || request.getRequestURI().startsWith("/api/customer/")) {
            chain.doFilter(request, response);
            return;
        }
        try {
            Claims claims = jwtService.parse(header.substring(7).trim(), JwtService.TYPE_ACCESS);
            User user = userRepository.findById(claims.getSubject())
                    .orElseThrow(() -> ApiException.unauthorized("USER_NOT_FOUND", "Tai khoan khong ton tai."));
            if (!user.accountActive()) {
                throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "ACCOUNT_BANNED",
                        "Tai khoan da bi khoa.");
            }
            if (user.tokenRevoked(JwtService.issuedAt(claims))) {
                // Da doi mat khau / dang xuat moi noi sau khi token nay duoc cap.
                throw ApiException.unauthorized("TOKEN_REVOKED", "Phien dang nhap da bi thu hoi. Vui long dang nhap lai.");
            }
            AuthUser principal = AuthUser.of(user);
            var auth = new UsernamePasswordAuthenticationToken(principal, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
            SecurityContextHolder.getContext().setAuthentication(auth);
        } catch (ApiException ex) {
            if (isPublic(request)) {
                // Route cong khai: bo qua token loi, xu ly nhu khach.
                chain.doFilter(request, response);
                return;
            }
            response.setStatus(ex.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            objectMapper.writeValue(response.getWriter(),
                    ApiResponse.error(ex.getStatus(), ex.getErrorCode(), ex.getMessage()));
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isPublic(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/auth/");
    }
}
