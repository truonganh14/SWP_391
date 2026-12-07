package com.dineaura.security;

import com.dineaura.exception.ApiException;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Subscription;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.service.SubscriptionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.ArrayList;
import java.util.List;

/**
 * Middleware phan quyen theo goi dich vu (sau buoc xac thuc token + role cua Spring Security):
 * <ol>
 *   <li>Route co {@link RequirePlan}: nha hang phai co goi con han va (neu khai bao) goi co du tinh nang.</li>
 *   <li>Route khac, nguoi goi la MANAGER / STAFF / KDS: neu bat {@code app.plan-guard.block-staff-when-expired}
 *       (mac dinh bat) thi goi het han se chan het API nhan vien, tru {@code /api/users/me}. Owner khong bi chan
 *       de con vao gia han goi.</li>
 * </ol>
 * Super Admin va request khong dang nhap (khach, /auth) khong di qua kiem tra nay.
 */
@Component
@RequiredArgsConstructor
public class PlanGuardInterceptor implements HandlerInterceptor {
    /** Duong dan nhan vien luon dung duoc du goi het han (xem/sua ho so cua minh, doi mat khau). */
    static final String SELF_PREFIX = "/api/users/me";

    private final SubscriptionService subscriptionService;
    private final RestaurantRepository restaurantRepository;

    @Value("${app.plan-guard.block-staff-when-expired:true}")
    private boolean blockStaffWhenExpired = true;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) return true;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthUser me)) return true;
        if (me.is(Role.ADMIN)) return true;

        RequirePlan annotation = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), RequirePlan.class);
        if (annotation == null) {
            annotation = AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), RequirePlan.class);
        }
        if (annotation != null) {
            check(me, annotation.permissions());
        } else if (blockStaffWhenExpired && me.is(Role.MANAGER, Role.STAFF, Role.KDS)
                && !isSelfPath(request.getRequestURI())) {
            check(me, new String[0]);
        }
        return true;
    }

    /** Nem 403 neu nha hang cua {@code me} bi khoa, khong co goi con han hoac goi thieu tinh nang. */
    public void check(AuthUser me, String... permissions) {
        if (me.restaurantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NO_RESTAURANT", "Tai khoan chua thuoc nha hang nao.");
        }
        Restaurant restaurant = restaurantRepository.findById(me.restaurantId()).orElse(null);
        if (restaurant == null || !restaurant.active()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "RESTAURANT_INACTIVE",
                    "Nha hang dang bi khoa. Vui long lien he quan tri he thong.");
        }
        Subscription current = subscriptionService.findCurrent(me.restaurantId()).orElse(null);
        if (current == null) {
            if (subscriptionService.hasEverSubscribed(me.restaurantId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "PLAN_EXPIRED",
                        "Goi dich vu cua nha hang da het han. Vui long gia han de tiep tuc su dung.");
            }
            throw new ApiException(HttpStatus.FORBIDDEN, "NO_ACTIVE_PLAN",
                    "Nha hang chua co goi dich vu dang hoat dong.");
        }
        List<String> missing = new ArrayList<>();
        for (String permission : permissions) {
            if (current.getPlan() == null || !current.getPlan().hasPermission(permission)) {
                missing.add(permission);
            }
        }
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PLAN_FEATURE_NOT_INCLUDED",
                    "Goi hien tai khong bao gom tinh nang: " + String.join(", ", missing)
                            + ". Vui long nang cap goi.");
        }
    }

    static boolean isSelfPath(String uri) {
        return uri != null && (uri.equals(SELF_PREFIX) || uri.startsWith(SELF_PREFIX + "/"));
    }
}
