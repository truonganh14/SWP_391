package com.dineaura.admin;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** WF1 - Admin loc danh sach nha hang: sap het han (<= 7 ngay) va theo goi. */
class AdminRestaurantServiceTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final AdminRestaurantService service = new AdminRestaurantService(mongo);

    private String listQuery(String planState, String planId) {
        when(mongo.count(any(Query.class), eq(Restaurant.class))).thenReturn(0L);
        when(mongo.find(any(Query.class), eq(Restaurant.class))).thenReturn(List.of());
        service.list(null, null, planState, planId, 1, 10);
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(mongo).count(captor.capture(), eq(Restaurant.class));
        return captor.getValue().getQueryObject().toString();
    }

    @Test
    void planStateExpiringLaGoiConHanNhungHetTrong7Ngay() {
        String q = listQuery("expiring", null);
        assertThat(q).contains("subscriptionExpireTime").contains("$gt").contains("$lte");
    }

    @Test
    void planStateExpiredVaNoneKhongBiAnhHuongBoiLocMoi() {
        assertThat(listQuery("expired", null)).contains("$lte").doesNotContain("$gt");
    }

    @Test
    void locTheoGoiDungObjectIdVaTuChoiMaSai() {
        String planId = "6b2022c775064f2646491541";
        assertThat(listQuery(null, planId)).contains("subscriptionId").contains(planId);
        assertThatThrownBy(() -> service.list(null, null, null, "khong-hop-le", 1, 10))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getErrorCode()).isEqualTo("INVALID_PLAN"));
    }
}
