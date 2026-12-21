package com.dineaura.customer;

import com.dineaura.branch.BranchRepository;
import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.restaurant.RestaurantStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** WF1 - nha hang bi ADMIN khoa thi khach dang ngoi ban cung khong dung duoc cac API cua phien. */
class GuestAuthInterceptorTest {
    private final GuestTokenService tokens = mock(GuestTokenService.class);
    private final GuestSessionRepository sessions = mock(GuestSessionRepository.class);
    private final RestaurantRepository restaurants = mock(RestaurantRepository.class);
    private final BranchOpenCheck guard = new BranchOpenCheck(mock(BranchRepository.class), restaurants);
    private final GuestAuthInterceptor interceptor = new GuestAuthInterceptor(tokens, sessions, guard);

    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/customer/cart");
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final GuestSession session = mock(GuestSession.class);

    @BeforeEach
    void guestWithOpenSession() {
        request.addHeader("Authorization", "Bearer token");
        GuestPrincipal guest = mock(GuestPrincipal.class);
        when(guest.sessionId()).thenReturn("s1");
        when(tokens.parse("token")).thenReturn(guest);
        when(session.open()).thenReturn(true);
        when(session.getRestaurantId()).thenReturn("r1");
        when(sessions.findById("s1")).thenReturn(Optional.of(session));
    }

    private Restaurant restaurant(RestaurantStatus status) {
        Restaurant r = new Restaurant();
        r.setId("r1");
        r.setStatus(status);
        return r;
    }

    @Test
    void nhaHangDangHoatDongThiChoQua() {
        when(restaurants.findById("r1")).thenReturn(Optional.of(restaurant(RestaurantStatus.active)));

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
    }

    @Test
    void nhaHangBiKhoaThiChanCaKhachDangNgoiBan() {
        when(restaurants.findById("r1")).thenReturn(Optional.of(restaurant(RestaurantStatus.inactive)));

        assertThatThrownBy(() -> interceptor.preHandle(request, response, new Object()))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo("RESTAURANT_NOT_ACTIVE");
                    assertThat(e.getStatus().value()).isEqualTo(400);
                });
    }

    @Test
    void moKhoaThiKhachDungLaiDuoc() {
        when(restaurants.findById("r1")).thenReturn(Optional.of(restaurant(RestaurantStatus.inactive)))
                .thenReturn(Optional.of(restaurant(RestaurantStatus.active)));

        assertThatThrownBy(() -> interceptor.preHandle(request, response, new Object()))
                .isInstanceOf(ApiException.class);
        assertThatCode(() -> interceptor.preHandle(request, response, new Object())).doesNotThrowAnyException();
    }

    @Test
    void phienDaDongVanBaoTokenHetHan() {
        when(session.open()).thenReturn(false);

        assertThatThrownBy(() -> interceptor.preHandle(request, response, new Object()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getErrorCode()).isEqualTo("TOKEN_EXPIRED"));
    }
}
