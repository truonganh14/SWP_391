package com.dineaura.plan;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** WF1 - ADMIN khoa nha hang thi OWNER, MANAGER, STAFF, KDS khong dung duoc API quan ly cho toi khi mo khoa (BR1-23). */
class PlanGuardInterceptorTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PlanGuardInterceptor guard = new PlanGuardInterceptor(mongo);
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    public void anyEndpoint() {
    }

    private HandlerMethod handler() throws Exception {
        return new HandlerMethod(this, PlanGuardInterceptorTest.class.getMethod("anyEndpoint"));
    }

    private static void loginAs(Role role, String restaurantId) {
        AuthUser me = new AuthUser("u1", "u1@x.test", "u1", role, restaurantId, null);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(me, null, List.of()));
    }

    private void restaurantIs(RestaurantStatus status) {
        Restaurant r = new Restaurant();
        r.setId("r1");
        r.setStatus(status);
        when(mongo.findById("r1", Restaurant.class)).thenReturn(r);
    }

    private boolean call(String uri) throws Exception {
        return guard.preHandle(new MockHttpServletRequest("GET", uri), response, handler());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void nhaHangBiKhoaChanMoiVaiTroTrongNhaHang() {
        restaurantIs(RestaurantStatus.inactive);
        for (Role role : List.of(Role.OWNER, Role.MANAGER, Role.STAFF, Role.KDS)) {
            loginAs(role, "r1");
            assertThatThrownBy(() -> call("/api/branches/"))
                    .as(role.name())
                    .isInstanceOfSatisfying(ApiException.class, e -> {
                        assertThat(e.getErrorCode()).isEqualTo("RESTAURANT_INACTIVE");
                        assertThat(e.getStatus().value()).isEqualTo(409);
                    });
        }
    }

    @Test
    void moKhoaThiDungLaiDuocNgayKhongCanDangNhapLai() throws Exception {
        loginAs(Role.STAFF, "r1");
        restaurantIs(RestaurantStatus.inactive);
        assertThatThrownBy(() -> call("/api/branches/x/orders/active")).isInstanceOf(ApiException.class);

        restaurantIs(RestaurantStatus.active);
        assertThat(call("/api/branches/x/orders/active")).isTrue();
    }

    @Test
    void nhaHangBiKhoaVanChoXemHoSoVaGoiDeGuiYeuCau() {
        restaurantIs(RestaurantStatus.inactive);
        loginAs(Role.OWNER, "r1");
        for (String uri : List.of("/api/users/me", "/api/restaurants/owned", "/api/restaurants/owned/plans", "/api/restaurants/owned/plan-payments")) {
            assertThatCode(() -> call(uri)).as(uri).doesNotThrowAnyException();
        }
    }

    private void planExpiresAt(Instant expiry) {
        Restaurant r = new Restaurant();
        r.setId("r1");
        r.setStatus(RestaurantStatus.active);
        r.setSubscriptionId("p1");
        r.setSubscriptionExpireTime(expiry);
        when(mongo.findById("r1", Restaurant.class)).thenReturn(r);
    }

    /** BR1-20 (T104). */
    @Test
    void goiHetHanChanOwnerVaManagerNhungStaffVaKdsVanPhucVu() {
        planExpiresAt(Instant.now().minusSeconds(1));
        for (Role role : List.of(Role.OWNER, Role.MANAGER)) {
            loginAs(role, "r1");
            assertThatThrownBy(() -> call("/api/branches/"))
                    .as(role.name())
                    .isInstanceOfSatisfying(ApiException.class, e -> {
                        assertThat(e.getErrorCode()).isEqualTo("SUBSCRIPTION_EXPIRED");
                        assertThat(e.getStatus().value()).isEqualTo(409);
                    });
        }
        for (Role role : List.of(Role.STAFF, Role.KDS)) {
            loginAs(role, "r1");
            assertThatCode(() -> call("/api/branches/x/orders/active")).as(role.name()).doesNotThrowAnyException();
        }
    }

    /** BR1-20 (T104): het han van xem duoc ho so va trang gia han; con han thi khong chan. */
    @Test
    void goiHetHanVanMoHoSoVaTrangGiaHan() {
        loginAs(Role.OWNER, "r1");
        planExpiresAt(Instant.now().minusSeconds(1));
        for (String uri : List.of("/api/users/me", "/api/restaurants/owned", "/api/restaurants/owned/plans")) {
            assertThatCode(() -> call(uri)).as(uri).doesNotThrowAnyException();
        }
        planExpiresAt(Instant.now().plusSeconds(60));
        assertThatCode(() -> call("/api/branches/")).doesNotThrowAnyException();
    }

    @Test
    void adminKhongBiChanVaNguoiChuaCoNhaHangDuocQua() {
        restaurantIs(RestaurantStatus.inactive);
        loginAs(Role.ADMIN, null);
        assertThatCode(() -> call("/api/branches/")).doesNotThrowAnyException();
        loginAs(Role.OWNER, null);
        assertThatCode(() -> call("/api/branches/")).doesNotThrowAnyException();
    }

    private void restaurantHasPlan(boolean withPlan) {
        Restaurant r = new Restaurant();
        r.setId("r1");
        r.setStatus(RestaurantStatus.active);
        if (withPlan) {
            r.setSubscriptionId("6b2022c775064f2646491541");
            r.setSubscriptionExpireTime(java.time.Instant.now().plus(java.time.Duration.ofDays(5)));
        }
        when(mongo.findById("r1", Restaurant.class)).thenReturn(r);
    }

    @Test
    void nhaHangChuaMuaGoiThiOwnerVaManagerKhongDungDuocApiQuanLy() {
        // Khong con goi dung thu / goi mac dinh: phai tu mua goi (BR1-21).
        restaurantHasPlan(false);
        for (Role role : List.of(Role.OWNER, Role.MANAGER)) {
            loginAs(role, "r1");
            assertThatThrownBy(() -> call("/api/branches/"))
                    .as(role.name())
                    .isInstanceOfSatisfying(ApiException.class, e -> {
                        assertThat(e.getErrorCode()).isEqualTo("SUBSCRIPTION_NOT_FOUND");
                        assertThat(e.getStatus().value()).isEqualTo(409);
                    });
        }
    }

    @Test
    void nhaHangChuaMuaGoiVanXemHoSoXemGoiVaMuaGoi() {
        restaurantHasPlan(false);
        loginAs(Role.OWNER, "r1");
        for (String uri : List.of("/api/users/me", "/api/restaurants/owned", "/api/restaurants/owned/plans",
                "/api/restaurants/owned/plan-payments", "/api/restaurants/", "/api/restaurants")) {
            assertThatCode(() -> call(uri)).as(uri).doesNotThrowAnyException();
        }
        // Chi khop dung duong dan ho so: cac duong dan con van bi chan.
        assertThatThrownBy(() -> call("/api/restaurants/bank-account")).isInstanceOf(ApiException.class);
    }

    @Test
    void nhaHangDaMuaGoiConHanThiOwnerDungBinhThuong() throws Exception {
        restaurantHasPlan(true);
        loginAs(Role.OWNER, "r1");
        assertThat(call("/api/branches/")).isTrue();
    }

    @Test
    void nhanVienKhongBiChanBoiLuatChuaMuaGoi() throws Exception {
        // Nhan vien chi ton tai khi nha hang da co chi nhanh (can goi); luat nay chi nham vao OWNER / MANAGER.
        restaurantHasPlan(false);
        loginAs(Role.STAFF, "r1");
        assertThat(call("/api/branches/x/orders/active")).isTrue();
    }
}
