package com.dineaura.security;

import com.dineaura.exception.ApiException;
import com.dineaura.model.PlanSnapshot;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Subscription;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.service.SubscriptionService;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Method;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanGuardInterceptorTest {
    @Mock SubscriptionService subscriptionService;
    @Mock RestaurantRepository restaurantRepository;
    PlanGuardInterceptor guard;

    final String restaurantId = new ObjectId().toHexString();
    Restaurant restaurant;

    // ---- cac controller gia de lay HandlerMethod ----
    static class Plain {
        public void open() {
        }
    }

    static class Guarded {
        @RequirePlan
        public void anyPlan() {
        }

        @RequirePlan(permissions = "KDS")
        public void kdsOnly() {
        }

        @RequirePlan(permissions = {"KDS", "REPORTS"})
        public void kdsAndReports() {
        }
    }

    @RequirePlan(permissions = "REPORTS")
    static class GuardedClass {
        public void inherits() {
        }
    }

    @BeforeEach
    void setUp() {
        guard = new PlanGuardInterceptor(subscriptionService, restaurantRepository);
        restaurant = new Restaurant();
        restaurant.setId(restaurantId);
        restaurant.setStatus(Restaurant.STATUS_ACTIVE);
        when(restaurantRepository.findById(restaurantId)).thenReturn(Optional.of(restaurant));
        when(subscriptionService.findCurrent(restaurantId)).thenReturn(Optional.empty());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private AuthUser login(Role role, String restaurant) {
        AuthUser user = new AuthUser(new ObjectId().toHexString(), "u@x.com", "U", role, restaurant, null);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
        return user;
    }

    private void withPlan(String... permissions) {
        PlanSnapshot plan = new PlanSnapshot();
        plan.setName("Pro");
        plan.setPermissions(Set.of(permissions));
        Subscription sub = new Subscription();
        sub.setPlan(plan);
        sub.setEndDate(Instant.now().plus(5, ChronoUnit.DAYS));
        when(subscriptionService.findCurrent(restaurantId)).thenReturn(Optional.of(sub));
    }

    private void everSubscribed() {
        when(subscriptionService.hasEverSubscribed(restaurantId)).thenReturn(true);
    }

    private boolean call(Object bean, String method, String uri) throws Exception {
        Method m = bean.getClass().getMethod(method);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        return guard.preHandle(request, new MockHttpServletResponse(), new HandlerMethod(bean, m));
    }

    private static void assertDenied(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus().value()).isEqualTo(403);
            assertThat(e.getErrorCode()).isEqualTo(code);
        });
    }

    // ---- @RequirePlan ----

    @Test
    void superAdminAndAnonymousAreNeverChecked() throws Exception {
        assertThat(call(new Guarded(), "kdsOnly", "/api/x")).isTrue();   // chua dang nhap: de Spring Security lo
        login(Role.ADMIN, null);
        assertThat(call(new Guarded(), "kdsOnly", "/api/x")).isTrue();
    }

    @Test
    void routeWithoutAnnotationIsOpenToOwnerEvenWhenPlanExpired() throws Exception {
        login(Role.OWNER, restaurantId);
        everSubscribed();

        assertThat(call(new Plain(), "open", "/api/owner/plan-registrations")).isTrue();   // Owner con vao gia han duoc
    }

    @Test
    void ownerWithoutAnyPlanIsToldToSubscribe() {
        login(Role.OWNER, restaurantId);

        assertDenied(() -> call(new Guarded(), "anyPlan", "/api/x"), "NO_ACTIVE_PLAN");
    }

    @Test
    void ownerWithExpiredPlanIsToldItExpired() {
        login(Role.OWNER, restaurantId);
        everSubscribed();

        assertDenied(() -> call(new Guarded(), "anyPlan", "/api/x"), "PLAN_EXPIRED");
    }

    @Test
    void activePlanPassesWhenNoPermissionIsRequired() throws Exception {
        login(Role.OWNER, restaurantId);
        withPlan();

        assertThat(call(new Guarded(), "anyPlan", "/api/x")).isTrue();
    }

    @Test
    void missingFeatureIsRejectedAndNamesTheFeature() {
        login(Role.MANAGER, restaurantId);
        withPlan("REPORTS");

        assertThatThrownBy(() -> call(new Guarded(), "kdsAndReports", "/api/x"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo("PLAN_FEATURE_NOT_INCLUDED");
                    assertThat(e.getMessage()).contains("KDS").doesNotContain("REPORTS");   // chi bao cai con thieu
                });
    }

    @Test
    void featureMatchIgnoresCase() throws Exception {
        login(Role.STAFF, restaurantId);
        withPlan("kds", "Reports");   // khac hoa/thuong so voi annotation

        assertThat(call(new Guarded(), "kdsAndReports", "/api/x")).isTrue();
    }

    @Test
    void classLevelAnnotationAppliesToEveryMethod() throws Exception {
        login(Role.OWNER, restaurantId);
        withPlan("KDS");
        assertDenied(() -> call(new GuardedClass(), "inherits", "/api/x"), "PLAN_FEATURE_NOT_INCLUDED");

        withPlan("REPORTS");
        assertThat(call(new GuardedClass(), "inherits", "/api/x")).isTrue();
    }

    @Test
    void lockedRestaurantIsBlockedEvenWithAValidPlan() {
        login(Role.OWNER, restaurantId);
        withPlan("KDS");
        restaurant.setStatus(Restaurant.STATUS_INACTIVE);

        assertDenied(() -> call(new Guarded(), "kdsOnly", "/api/x"), "RESTAURANT_INACTIVE");
    }

    @Test
    void accountWithoutRestaurantIsRejected() {
        login(Role.OWNER, null);

        assertDenied(() -> call(new Guarded(), "anyPlan", "/api/x"), "NO_RESTAURANT");
    }

    // ---- chan nhan vien khi goi het han (khong can annotation) ----

    @Test
    void staffAreBlockedEverywhereWhenThePlanExpired() {
        everSubscribed();
        for (Role role : new Role[]{Role.MANAGER, Role.STAFF, Role.KDS}) {
            login(role, restaurantId);
            assertDenied(() -> call(new Plain(), "open", "/api/orders"), "PLAN_EXPIRED");
        }
    }

    @Test
    void staffAreNotBlockedWhilePlanIsActive() throws Exception {
        login(Role.STAFF, restaurantId);
        withPlan();

        assertThat(call(new Plain(), "open", "/api/orders")).isTrue();
    }

    @Test
    void staffCanStillReachTheirOwnProfileWhenPlanExpired() throws Exception {
        login(Role.STAFF, restaurantId);
        everSubscribed();

        assertThat(call(new Plain(), "open", "/api/users/me")).isTrue();
        assertThat(call(new Plain(), "open", "/api/users/me/password")).isTrue();
        // tien to giong nhung khong phai /api/users/me
        assertDenied(() -> call(new Plain(), "open", "/api/users/menu"), "PLAN_EXPIRED");
    }

    @Test
    void blockingStaffCanBeSwitchedOff() throws Exception {
        ReflectionTestUtils.setField(guard, "blockStaffWhenExpired", false);
        login(Role.STAFF, restaurantId);
        everSubscribed();

        assertThat(call(new Plain(), "open", "/api/orders")).isTrue();
        // nhung @RequirePlan van duoc ap dung
        assertDenied(() -> call(new Guarded(), "anyPlan", "/api/x"), "PLAN_EXPIRED");
    }

    @Test
    void ownerIsNotAffectedByTheStaffRule() {
        login(Role.OWNER, restaurantId);
        everSubscribed();

        assertThatCode(() -> call(new Plain(), "open", "/api/orders")).doesNotThrowAnyException();
    }
}
