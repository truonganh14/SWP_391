package com.dineaura.plan;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** WF1 - kich hoat goi ghi lich su (BR1-20) va giu quy tac cong don / gioi han chi nhanh. */
class PlanActivationServiceTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PlanActivationService service = new PlanActivationService(mongo);

    private final String restaurantId = new ObjectId().toHexString();
    private final String planId = new ObjectId().toHexString();
    private Restaurant restaurant;

    @BeforeEach
    void setUp() {
        restaurant = new Restaurant();
        restaurant.setId(restaurantId);
        restaurant.setName("Quan Mot");
        when(mongo.findById(restaurantId, Restaurant.class)).thenReturn(restaurant);
        when(mongo.findById(planId, Plan.class)).thenReturn(plan(3, true));
        when(mongo.insert(any(PlanActivation.class))).thenAnswer(i -> i.getArgument(0));
    }

    private Plan plan(int branches, boolean active) {
        Plan p = new Plan();
        p.setId(planId);
        p.setName("Pro");
        p.setNumberOfBranch(branches);
        p.setIsActive(active);
        Plan.Price price = new Plan.Price();
        price.setNumberOfMonths(3);
        price.setPrice(300_000L);
        p.setPrice(List.of(price));
        return p;
    }

    @Test
    void kichHoatThuCongGhiMotDongLichSuMANUAL() {
        PlanActivation log = service.activate(restaurantId, planId, 3, "admin1", PlanActivation.MANUAL, null);

        assertThat(log.getSource()).isEqualTo("MANUAL");
        assertThat(log.getActivatedBy()).isEqualTo("admin1");
        assertThat(log.getRestaurantId()).isEqualTo(restaurantId);
        assertThat(log.getPlan().getName()).isEqualTo("Pro");
        assertThat(log.getPlan().getPrice()).isEqualTo(300_000L);
        assertThat(log.getPreviousExpireTime()).isNull();
        assertThat(log.getNewExpireTime()).isAfter(Instant.now().plus(80, ChronoUnit.DAYS));
        verify(mongo).insert(any(PlanActivation.class));
    }

    @Test
    void duyetYeuCauGhiNguonREQUESTKemMaYeuCau() {
        PlanActivation log = service.activate(restaurantId, planId, 3, "admin1", PlanActivation.REQUEST, "req-1");

        assertThat(log.getSource()).isEqualTo("REQUEST");
        assertThat(log.getRequestId()).isEqualTo("req-1");
    }

    @Test
    void giaHanCungGoiConHanThiCongDonVaGhiHanCu() {
        Instant current = Instant.now().plus(10, ChronoUnit.DAYS);
        restaurant.setSubscriptionId(planId);
        restaurant.setSubscriptionExpireTime(current);

        PlanActivation log = service.activate(restaurantId, planId, 3, "admin1", PlanActivation.MANUAL, null);

        assertThat(log.getPreviousExpireTime()).isEqualTo(current);
        assertThat(log.getNewExpireTime()).isAfter(current.plus(80, ChronoUnit.DAYS));
    }

    @Test
    void soThangNgoaiBangGiaVanKichHoatDuocNhungGiaLaNull() {
        PlanActivation log = service.activate(restaurantId, planId, 7, "admin1", PlanActivation.MANUAL, null);

        assertThat(log.getPlan().getNumberOfMonths()).isEqualTo(7);
        assertThat(log.getPlan().getPrice()).isNull();
    }

    @Test
    void vuotGioiHanChiNhanhThiKhongKichHoatVaKhongGhiLichSu() {
        when(mongo.count(any(Query.class), eq(com.dineaura.branch.Branch.class))).thenReturn(5L);

        assertThatThrownBy(() -> service.activate(restaurantId, planId, 3, "admin1", PlanActivation.MANUAL, null))
                .satisfies(t -> assertThat(((ApiException) t).getErrorCode()).isEqualTo("PLAN_BRANCH_LIMIT"));
        verify(mongo, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Restaurant.class));
        verify(mongo, never()).insert(any(PlanActivation.class));
    }

    @Test
    void goiNgungBanKhongGanMoiDuocNhungGiaHanGoiDangDungThiDuoc() {
        when(mongo.findById(planId, Plan.class)).thenReturn(plan(3, false));
        assertThatThrownBy(() -> service.activate(restaurantId, planId, 3, "admin1", PlanActivation.MANUAL, null))
                .satisfies(t -> assertThat(((ApiException) t).getErrorCode()).isEqualTo("PLAN_INACTIVE"));

        restaurant.setSubscriptionId(planId);
        assertThat(service.activate(restaurantId, planId, 3, "admin1", PlanActivation.MANUAL, null)).isNotNull();
    }

    @Test
    void capNhatNhaHangDuaVaoGoiMoi() {
        service.activate(restaurantId, planId, 3, "admin1", PlanActivation.MANUAL, null);

        ArgumentCaptor<UpdateDefinition> update = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).updateFirst(any(Query.class), update.capture(), eq(Restaurant.class));
        assertThat(update.getValue().getUpdateObject().toString()).contains("subscriptionId").contains("subscriptionExpireTime");
    }
}
