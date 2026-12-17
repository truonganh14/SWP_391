package com.dineaura.admin;

import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.SubscriptionBilling.Paid;
import com.dineaura.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** WF1 - dashboard admin: so tai khoan hoat dong / bi khoa phai phan anh dung trang thai hien tai. */
class AdminDashboardServiceTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final AdminDashboardService service = new AdminDashboardService(mongo);

    @SuppressWarnings("unchecked")
    @Test
    void demTaiKhoanHoatDongVaBiKhoaTheoTrangThai() {
        when(mongo.count(any(Query.class), eq(User.class))).thenAnswer(call -> {
            String q = ((Query) call.getArgument(0)).getQueryObject().toString();
            if (q.contains("banned")) return 2L;
            if (q.contains("inactive")) return 1L;
            if (q.contains("status") && q.contains("active")) return 7L;
            return 10L;
        });
        when(mongo.count(any(Query.class), eq(Restaurant.class))).thenReturn(0L);

        Map<String, Object> users = (Map<String, Object>) service.summary().get("users");

        assertThat(users.get("total")).isEqualTo(10L);
        assertThat(users.get("active")).isEqualTo(7L);
        assertThat(users.get("banned")).isEqualTo(2L);
        assertThat(users.get("inactive")).isEqualTo(1L);
    }

    @SuppressWarnings("unchecked")
    @Test
    void doanhThuTheoNgayTuanThang() {
        Instant now = Instant.now();
        Restaurant r = new Restaurant();
        r.setSubscriptionPayments(List.of(
                new Paid("A", "VIP1", 1, 100_000, now.minusSeconds(60), now, 1),
                new Paid("B", "VIP2", 1, 200_000, now.minus(Duration.ofDays(3)), now, 2),
                new Paid("C", "VIP2", 1, 400_000, now.minus(Duration.ofDays(20)), now, 3),
                new Paid("D", "VIP2", 1, 800_000, now.minus(Duration.ofDays(40)), now, 4)));
        when(mongo.find(any(Query.class), eq(Restaurant.class))).thenReturn(List.of(r));

        Map<String, Object> rev = service.revenue(now);

        assertThat(((Map<String, Object>) rev.get("today")).get("amount")).isEqualTo(100_000L);
        assertThat(((Map<String, Object>) rev.get("last7Days")).get("amount")).isEqualTo(300_000L);
        assertThat(((Map<String, Object>) rev.get("last30Days")).get("amount")).isEqualTo(700_000L);
        assertThat(((Map<String, Object>) rev.get("last30Days")).get("payments")).isEqualTo(3L);
    }

    @SuppressWarnings("unchecked")
    @Test
    void doanhThuBangKhongKhiChuaCoThanhToan() {
        when(mongo.find(any(Query.class), eq(Restaurant.class))).thenReturn(List.of());
        Map<String, Object> rev = service.revenue(Instant.now());
        assertThat(((Map<String, Object>) rev.get("today")).get("amount")).isEqualTo(0L);
    }
}
