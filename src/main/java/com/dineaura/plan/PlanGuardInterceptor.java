package com.dineaura.plan;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.security.AuthUser;
import com.dineaura.security.CurrentUser;
import com.dineaura.user.Role;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * WF1 - Middleware theo goi dich vu, chay SAU buoc kiem tra token + vai tro cua Spring Security
 * (JwtAuthFilter + SecurityConfig / @PreAuthorize). Voi moi request da dang nhap cua nguoi thuoc mot nha hang:
 * <ol>
 *   <li>Nha hang bi admin khoa: 409 RESTAURANT_INACTIVE.</li>
 *   <li>Goi het han: 409 SUBSCRIPTION_EXPIRED cho OWNER / MANAGER. STAFF va KDS van phuc vu khach binh thuong
 *       (giong WF2: het han chi khoa phan quan ly, khong lam dung ca ca lam).</li>
 *   <li>Route co {@link RequirePlan}: goi phai co du quyen, thieu thi 403 PLAN_FEATURE_NOT_INCLUDED.</li>
 * </ol>
 * Khong chan: ADMIN, khach (guest token), nguoi chua co nha hang, va cac route tu xem / sua ho so cua minh,
 * xem nha hang cua minh (de frontend hien thong bao "goi het han").
 * Ma loi trung voi ma WF2 dang dung (common/SubscriptionAccess, BranchService) de frontend chi can mot bang thong bao.
 */
@Component
@RequiredArgsConstructor
public class PlanGuardInterceptor implements HandlerInterceptor {
    static final List<String> ALWAYS_ALLOWED = List.of("/api/users/me", "/api/restaurants/owned");

    private final MongoTemplate mongo;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) return true;
        AuthUser me = CurrentUser.find().orElse(null);
        if (me == null || me.is(Role.ADMIN) || me.restaurantId() == null) return true;
        if (alwaysAllowed(request.getRequestURI())) return true;

        Restaurant restaurant = mongo.findById(me.restaurantId(), Restaurant.class);
        if (restaurant == null) return true;
        if (restaurant.getStatus() == RestaurantStatus.inactive) {
            throw ApiException.conflict("RESTAURANT_INACTIVE",
                    "Nha hang dang bi khoa. Vui long lien he quan tri he thong.");
        }
        Instant expiry = restaurant.getSubscriptionExpireTime();
        boolean manages = me.is(Role.OWNER) || me.is(Role.MANAGER);
        // Khong con goi dung thu / goi mac dinh: nha hang chua mua goi thi OWNER, MANAGER chi duoc xem ho so va mua goi.
        if (manages && !exactAllowed(request.getRequestURI())
                && (restaurant.getSubscriptionId() == null || restaurant.getSubscriptionId().isBlank())) {
            throw ApiException.conflict("SUBSCRIPTION_NOT_FOUND",
                    "Nha hang chua mua goi dich vu. Vui long mua goi de su dung.");
        }
        if (manages && expiry != null && !expiry.isAfter(Instant.now())) {
            throw ApiException.conflict("SUBSCRIPTION_EXPIRED",
                    "Goi dich vu da het han. Vui long lien he quan tri de gia han.");
        }
        RequirePlan required = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), RequirePlan.class);
        if (required == null) {
            required = AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), RequirePlan.class);
        }
        if (required != null && required.value().length > 0) requireRights(restaurant, required.value());
        return true;
    }

    private void requireRights(Restaurant restaurant, String[] rights) {
        Plan plan = restaurant.getSubscriptionId() == null ? null
                : mongo.findById(restaurant.getSubscriptionId(), Plan.class);
        if (plan == null) {
            throw ApiException.conflict("SUBSCRIPTION_NOT_FOUND", "Nha hang chua co goi dich vu.");
        }
        var missing = Arrays.stream(rights).filter(r -> !plan.hasRight(r)).toList();
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PLAN_FEATURE_NOT_INCLUDED",
                    "Goi hien tai khong co tinh nang: " + String.join(", ", missing) + ".");
        }
    }

    /** Ho so nha hang (sua ten, dia chi...) duoc phep truoc khi mua goi; chi khop DUNG duong dan, khong khop duong dan con. */
    static boolean exactAllowed(String uri) {
        return "/api/restaurants".equals(uri) || "/api/restaurants/".equals(uri);
    }

    static boolean alwaysAllowed(String uri) {
        return uri != null && ALWAYS_ALLOWED.stream().anyMatch(p -> uri.equals(p) || uri.startsWith(p + "/"));
    }
}
