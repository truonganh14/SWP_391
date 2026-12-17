package com.dineaura.admin;

import com.dineaura.restaurant.Restaurant;
import com.dineaura.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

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
}
