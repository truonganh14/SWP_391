package com.dineaura.plan;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** WF1 - yeu cau mua/gia han goi cua OWNER va ADMIN duyet (BR1-17..BR1-21, AC1-7..AC1-9). */
class PlanRequestServiceTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PlanActivationService activations = mock(PlanActivationService.class);
    private final PlanRequestService service = new PlanRequestService(mongo, activations);

    private final String restaurantId = new ObjectId().toHexString();
    private final String planId = new ObjectId().toHexString();
    private final String requestId = new ObjectId().toHexString();

    @BeforeEach
    void restaurantAndPlanExist() {
        Restaurant r = new Restaurant();
        r.setId(restaurantId);
        r.setName("Quan Mot");
        when(mongo.findById(restaurantId, Restaurant.class)).thenReturn(r);
        when(mongo.findById(planId, Plan.class)).thenReturn(plan(true));
        when(mongo.insert(any(PlanPurchaseRequest.class))).thenAnswer(i -> i.getArgument(0));
    }

    private Plan plan(boolean active) {
        Plan p = new Plan();
        p.setId(planId);
        p.setName("Pro");
        p.setNumberOfBranch(3);
        p.setIsActive(active);
        Plan.Price one = new Plan.Price();
        one.setNumberOfMonths(1);
        one.setPrice(120_000L);
        Plan.Price three = new Plan.Price();
        three.setNumberOfMonths(3);
        three.setPrice(300_000L);
        p.setPrice(List.of(one, three));
        return p;
    }

    private static String code(Throwable t) {
        return ((ApiException) t).getErrorCode();
    }

    private PlanPurchaseRequest pendingRequest() {
        PlanPurchaseRequest r = new PlanPurchaseRequest();
        r.setId(requestId);
        r.setRestaurantId(restaurantId);
        r.setPlan(PlanSnapshot.of(plan(true), 3));
        return r;
    }

    // ---- OWNER gui yeu cau ----

    @Test
    void ownerGuiYeuCauLuuPendingKemAnhChupGoi() {
        PlanPurchaseRequest saved = service.create("owner1", restaurantId, planId, 3, "  chuyen khoan roi ");

        assertThat(saved.getStatus()).isEqualTo(PlanPurchaseRequest.PENDING);
        assertThat(saved.getRestaurantId()).isEqualTo(restaurantId);
        assertThat(saved.getRequestedBy()).isEqualTo("owner1");
        assertThat(saved.getNote()).isEqualTo("chuyen khoan roi");
        assertThat(saved.getPlan().getName()).isEqualTo("Pro");
        assertThat(saved.getPlan().getNumberOfMonths()).isEqualTo(3);
        assertThat(saved.getPlan().getPrice()).isEqualTo(300_000L);
    }

    @Test
    void daCoYeuCauPendingThiTraPlanRequestPending() {
        when(mongo.exists(any(Query.class), eq(PlanPurchaseRequest.class))).thenReturn(true);

        assertThatThrownBy(() -> service.create("o", restaurantId, planId, 1, null))
                .satisfies(t -> assertThat(code(t)).isEqualTo("PLAN_REQUEST_PENDING"));
        verify(mongo, never()).insert(any(PlanPurchaseRequest.class));
    }

    @Test
    void haiYeuCauCungLucBiChanBoiChiMucDuyNhat() {
        when(mongo.insert(any(PlanPurchaseRequest.class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatThrownBy(() -> service.create("o", restaurantId, planId, 1, null))
                .satisfies(t -> assertThat(code(t)).isEqualTo("PLAN_REQUEST_PENDING"));
    }

    @Test
    void goiNgungBanHoacKhongCoThiTraPlanNotAvailable() {
        when(mongo.findById(planId, Plan.class)).thenReturn(plan(false));
        assertThatThrownBy(() -> service.create("o", restaurantId, planId, 1, null))
                .satisfies(t -> assertThat(code(t)).isEqualTo("PLAN_NOT_AVAILABLE"));

        assertThatThrownBy(() -> service.create("o", restaurantId, "khong-hop-le", 1, null))
                .satisfies(t -> assertThat(code(t)).isEqualTo("PLAN_NOT_AVAILABLE"));
    }

    @Test
    void soThangNgoaiBangGiaBiTuChoi() {
        assertThatThrownBy(() -> service.create("o", restaurantId, planId, 7, null))
                .satisfies(t -> assertThat(code(t)).isEqualTo("INVALID_MONTHS"));
    }

    @Test
    void ownerChuaCoNhaHangThiKhongGuiDuoc() {
        assertThatThrownBy(() -> service.create("o", null, planId, 1, null))
                .satisfies(t -> assertThat(code(t)).isEqualTo("RESTAURANT_NOT_FOUND"));
    }

    // ---- ADMIN duyet / tu choi ----

    @Test
    void duyetKichHoatDungQuyTacRoiGhiNguonRequest() {
        when(mongo.exists(any(Query.class), eq(PlanPurchaseRequest.class))).thenReturn(true);
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class),
                eq(PlanPurchaseRequest.class))).thenReturn(pendingRequest());

        service.approve(requestId, "admin1");

        verify(activations).activate(restaurantId, planId, 3, "admin1", PlanActivation.REQUEST, requestId);
    }

    @Test
    void duyetLanHaiBiChanVaKhongCongThoiGianLanNua() {
        when(mongo.exists(any(Query.class), eq(PlanPurchaseRequest.class))).thenReturn(true);
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class),
                eq(PlanPurchaseRequest.class))).thenReturn(null);

        assertThatThrownBy(() -> service.approve(requestId, "admin2"))
                .satisfies(t -> assertThat(code(t)).isEqualTo("PLAN_REQUEST_CLOSED"));
        verify(activations, never()).activate(any(), any(), org.mockito.ArgumentMatchers.anyInt(), any(), any(), any());
    }

    @Test
    void kichHoatLoiThiYeuCauTroVePending() {
        when(mongo.exists(any(Query.class), eq(PlanPurchaseRequest.class))).thenReturn(true);
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class),
                eq(PlanPurchaseRequest.class))).thenReturn(pendingRequest());
        when(activations.activate(any(), any(), org.mockito.ArgumentMatchers.anyInt(), any(), any(), any()))
                .thenThrow(ApiException.conflict("PLAN_BRANCH_LIMIT", "vuot gioi han"));

        assertThatThrownBy(() -> service.approve(requestId, "admin1"))
                .satisfies(t -> assertThat(code(t)).isEqualTo("PLAN_BRANCH_LIMIT"));

        ArgumentCaptor<UpdateDefinition> revert = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).updateFirst(any(Query.class), revert.capture(), eq(PlanPurchaseRequest.class));
        assertThat(revert.getValue().getUpdateObject().toString()).contains("PENDING");
    }

    @Test
    void yeuCauKhongTonTaiThiTra404() {
        assertThatThrownBy(() -> service.approve(requestId, "admin1"))
                .satisfies(t -> assertThat(code(t)).isEqualTo("PLAN_REQUEST_NOT_FOUND"));
    }

    @Test
    void tuChoiGhiLyDoVaYeuCauDaDongThiBaoClosed() {
        when(mongo.exists(any(Query.class), eq(PlanPurchaseRequest.class))).thenReturn(true);
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class),
                eq(PlanPurchaseRequest.class))).thenReturn(pendingRequest()).thenReturn(null);

        service.reject(requestId, "admin1", "  chua nhan duoc tien ");
        ArgumentCaptor<UpdateDefinition> update = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).findAndModify(any(Query.class), update.capture(), any(FindAndModifyOptions.class),
                eq(PlanPurchaseRequest.class));
        assertThat(update.getValue().getUpdateObject().toString()).contains("REJECTED").contains("chua nhan duoc tien");
        verify(activations, never()).activate(any(), any(), org.mockito.ArgumentMatchers.anyInt(), any(), any(), any());

        assertThatThrownBy(() -> service.reject(requestId, "admin1", "lai"))
                .satisfies(t -> assertThat(code(t)).isEqualTo("PLAN_REQUEST_CLOSED"));
    }

    @Test
    void locTrangThaiSaiBiTuChoi() {
        assertThatThrownBy(() -> service.list("XYZ", null, 1, 20))
                .satisfies(t -> assertThat(code(t)).isEqualTo("INVALID_STATUS"));
    }

    // ---- Lich su cua OWNER (BR1-21) ----

    @Test
    void lichSuChiTruyVanTheoNhaHangCuaOwner() {
        when(mongo.find(any(Query.class), eq(PlanPurchaseRequest.class))).thenReturn(List.of(pendingRequest()));
        when(mongo.find(any(Query.class), eq(PlanActivation.class))).thenReturn(List.of());

        Map<String, Object> history = service.history(restaurantId);

        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(q.capture(), eq(PlanPurchaseRequest.class));
        assertThat(q.getValue().getQueryObject().toJson()).contains(restaurantId);
        verify(mongo).find(q.capture(), eq(PlanActivation.class));
        assertThat(q.getValue().getQueryObject().toJson()).contains(restaurantId);
        assertThat(history).containsKeys("requests", "activations");
    }

    @Test
    void ownerChuaCoNhaHangThiLichSuRong() {
        Map<String, Object> history = service.history(null);

        assertThat((List<?>) history.get("requests")).isEmpty();
        assertThat((List<?>) history.get("activations")).isEmpty();
        verify(mongo, never()).find(any(Query.class), eq(PlanPurchaseRequest.class));
    }
}
