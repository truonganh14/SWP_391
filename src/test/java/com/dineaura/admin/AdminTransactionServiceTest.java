package com.dineaura.admin;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.SubscriptionBilling.Paid;
import com.dineaura.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** WF1 - Admin xem lich su thanh toan goi toan he thong: loc, tong hop, phan trang, xuat CSV. */
class AdminTransactionServiceTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final AdminTransactionService service = new AdminTransactionService(mongo);
    private final Instant now = Instant.now();

    @BeforeEach
    void data() {
        User owner = new User();
        owner.setId("507f1f77bcf86cd799439011");
        owner.setName("Chu A");
        owner.setEmail("a@example.com");
        Restaurant r1 = restaurant("r1", "=Pho Ha Noi", owner.getId(), List.of(
                new Paid("SUB1", "VIP1", 1, 100_000, now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(29)), 1),
                new Paid("SUB2", "VIP2", 3, 500_000, now.minus(Duration.ofDays(10)), now.plus(Duration.ofDays(80)), 2)));
        Restaurant r2 = restaurant("r2", "Bun Bo", "507f1f77bcf86cd799439012", List.of(
                new Paid("SUB3", "VIP1", 1, 100_000, now.minus(Duration.ofDays(2)), now.plus(Duration.ofDays(28)), 3)));
        when(mongo.find(any(Query.class), eq(Restaurant.class))).thenReturn(List.of(r1, r2));
        when(mongo.find(any(Query.class), eq(User.class))).thenReturn(List.of(owner));
    }

    private static Restaurant restaurant(String id, String name, String ownerId, List<Paid> paid) {
        Restaurant r = new Restaurant();
        r.setId(id);
        r.setName(name);
        r.setOwnerId(ownerId);
        r.setSubscriptionPayments(paid);
        return r;
    }

    @Test
    void sapXepMoiNhatTruocVaPhanTrang() {
        var page = service.list(null, null, null, null, null, 1, 2);
        assertThat(page.total()).isEqualTo(3);
        assertThat(page.items()).extracting(m -> m.get("code")).containsExactly("SUB1", "SUB3");
        assertThat(service.list(null, null, null, null, null, 2, 2).items()).extracting(m -> m.get("code")).containsExactly("SUB2");
    }

    @Test
    void locTheoGoiVaTuKhoa() {
        assertThat(service.list(null, "vip2", null, null, null, 1, 20).items()).extracting(m -> m.get("code")).containsExactly("SUB2");
        assertThat(service.list("bun bo", null, null, null, null, 1, 20).items()).extracting(m -> m.get("code")).containsExactly("SUB3");
        assertThat(service.list("a@example.com", null, null, null, null, 1, 20).total()).isEqualTo(2);
        assertThat(service.list("SUB1", null, null, null, null, 1, 20).total()).isEqualTo(1);
    }

    @Test
    void locTheoKhoangNgayBaoGomNgayCuoi() {
        String today = now.atZone(AdminDashboardService.BUSINESS_ZONE).toLocalDate().toString();
        String threeDaysAgo = now.atZone(AdminDashboardService.BUSINESS_ZONE).toLocalDate().minusDays(3).toString();
        assertThat(service.list(null, null, null, threeDaysAgo, today, 1, 20).total()).isEqualTo(2);
        assertThat(service.list(null, null, null, today, today, 1, 20).total()).isEqualTo(0);
    }

    @Test
    void tongHopTienVaDoanhThuTungGoi() {
        Map<String, Object> s = service.summary(null, null, null, null, null);
        assertThat(s.get("amount")).isEqualTo(700_000L);
        assertThat(s.get("payments")).isEqualTo(3L);
        assertThat(s.get("average")).isEqualTo(233_333L);
        @SuppressWarnings("unchecked") Map<String, Object> top = (Map<String, Object>) s.get("topPlan");
        assertThat(top.get("name")).isEqualTo("VIP2");
    }

    @Test
    void tongHopRongKhongLoi() {
        when(mongo.find(any(Query.class), eq(Restaurant.class))).thenReturn(List.of());
        Map<String, Object> s = service.summary(null, null, null, null, null);
        assertThat(s.get("amount")).isEqualTo(0L);
        assertThat(s.get("average")).isEqualTo(0L);
        assertThat(s.get("topPlan")).isNull();
    }

    @Test
    void ngayKhongHopLeVaKhoangNgaySaiBiTuChoi() {
        assertThatThrownBy(() -> service.list(null, null, null, "13/12/2026", null, 1, 20))
                .isInstanceOf(ApiException.class).hasMessageContaining("yyyy-MM-dd");
        assertThatThrownBy(() -> service.list(null, null, null, "2026-12-10", "2026-12-01", 1, 20))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void csvCoBomVaChongCongThuc() {
        String csv = service.exportCsv(null, null, null, null, null);
        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv.lines().count()).isEqualTo(4);
        assertThat(csv).contains("\"'=Pho Ha Noi\"").doesNotContain("\"=Pho Ha Noi\"");
    }

    @Test
    void locTheoNhaHangChiTraGiaoDichCuaNhaHangDo() {
        // mongo gia lap tra ve ca 2 nha hang; loc theo ma phai chay trong truy van DB, nen o day chi kiem tra truy van va id hop le.
        assertThat(service.list(null, null, "khong-phai-objectid", null, null, 1, 20).total()).isZero();
        org.mockito.ArgumentCaptor<Query> captor = org.mockito.ArgumentCaptor.forClass(Query.class);
        service.list(null, null, "507f1f77bcf86cd799439099", null, null, 1, 20);
        org.mockito.Mockito.verify(mongo, org.mockito.Mockito.atLeastOnce()).find(captor.capture(), eq(Restaurant.class));
        assertThat(captor.getAllValues().get(captor.getAllValues().size() - 1).getQueryObject().toString())
                .contains("507f1f77bcf86cd799439099");
    }
}
