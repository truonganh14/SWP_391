package com.dineaura.security;

import com.dineaura.common.ApiException;
import com.dineaura.common.ApiResponse;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongodb.MongoException;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.List;

/**
 * Doc "Authorization: Bearer <token>". Moi request nap lai user tu DB de
 * restaurantId/branchId/role/trang thai luon moi nhat.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {
    private static final OrRequestMatcher PUBLIC_ROUTES = new OrRequestMatcher(
            new AntPathRequestMatcher("/"), new AntPathRequestMatcher("/error"),
            new AntPathRequestMatcher("/auth/**"),
            new AntPathRequestMatcher("/api-docs/**"), new AntPathRequestMatcher("/api-docs.yaml"),
            new AntPathRequestMatcher("/swagger-ui/**"), new AntPathRequestMatcher("/swagger-ui.html"),
            new AntPathRequestMatcher("/actuator/health/**"));

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final HandlerExceptionResolver exceptionResolver;

    public JwtAuthFilter(JwtService jwtService, UserRepository userRepository, ObjectMapper objectMapper,
                         @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return PUBLIC_ROUTES.matches(request);
    }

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
                throw ApiException.unauthorized("TOKEN_REVOKED", "Phien dang nhap da ket thuc. Vui long dang nhap lai.");
            }
            if (user.getRole() == null) {
                throw ApiException.forbidden("Tai khoan chua duoc cap quyen.");
            }
            AuthUser principal = AuthUser.of(user);
            var auth = new UsernamePasswordAuthenticationToken(principal, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
            SecurityContextHolder.getContext().setAuthentication(auth);
        } catch (ApiException ex) {
            response.setStatus(ex.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            objectMapper.writeValue(response.getWriter(),
                    ApiResponse.error(ex.getStatus(), ex.getErrorCode(), ex.getMessage()));
            return;
        } catch (DataAccessException | MongoException ex) {
            exceptionResolver.resolveException(request, response, null, ex);
            return;
        }
        chain.doFilter(request, response);
    }

}
