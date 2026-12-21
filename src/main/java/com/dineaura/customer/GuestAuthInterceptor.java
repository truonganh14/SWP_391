package com.dineaura.customer;

import com.dineaura.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Bat buoc token guest cho cac API khach can phien ngoi ban (order, call-staff, payment).
 * Phien phai con mo (chua endedAt). Loi nem ApiException -> GlobalExceptionHandler format.
 */
@Component
@RequiredArgsConstructor
public class GuestAuthInterceptor implements HandlerInterceptor {
    private final GuestTokenService guestTokenService;
    private final GuestSessionRepository sessionRepository;
    private final BranchOpenCheck guard;

    // Doc guest token tren header, phien ban phai con mo; sai thi tra 401
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw ApiException.unauthorized("REQUIRE_GUEST_TOKEN",
                    "Token is required! Please register as guest first!");
        }
        GuestPrincipal guest = guestTokenService.parse(header.substring(7).trim());
        GuestSession session = guest.sessionId() == null ? null
                : sessionRepository.findById(guest.sessionId()).filter(GuestSession::open).orElse(null);
        if (session == null) {
            throw ApiException.unauthorized("TOKEN_EXPIRED",
                    "Your session has expired! Please register as guest again!");
        }
        guard.requireRestaurantActive(session.getRestaurantId());
        request.setAttribute(GuestPrincipal.REQUEST_ATTR, guest);
        return true;
    }
}
