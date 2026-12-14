package com.dineaura.plan;

import com.dineaura.restaurant.Restaurant;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** WF1 - OWNER xem danh muc goi (GET /api/plans). */
class PlanCatalogTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PlanService service = new PlanService(mongo);

    private static Plan plan(String id, String name, boolean active) {
        Plan p = new Plan();
        p.setId(id);
        p.setName(name);
        p.setIsActive(active);
        return p;
    }

    @Test
    void ownerThayGoiDangBanVaDanhDauGoiHienTai() {
        String restaurantId = new ObjectId().toHexString();
        Restaurant r = new Restaurant();
        r.setSubscriptionId("p1");
        when(mongo.findById(restaurantId, Restaurant.class)).thenReturn(r);
        when(mongo.find(any(Query.class), eq(Plan.class)))
                .thenReturn(List.of(plan("p1", "Co ban", true), plan("p2", "Nang cao", true)));

        List<Map<String, Object>> result = service.catalog(restaurantId);

        assertThat(result).extracting(m -> m.get("name")).containsExactly("Co ban", "Nang cao");
        assertThat(result).extracting(m -> m.get("isCurrent")).containsExactly(true, false);
        assertThat(result).allSatisfy(m -> assertThat(m).doesNotContainKeys("restaurantCount", "_id"));
    }

    @Test
    void goiNgungBanAnVoiOwnerKhacNhungVanHienVoiNhaHangDangDung() {
        String restaurantId = new ObjectId().toHexString();
        Restaurant r = new Restaurant();
        r.setSubscriptionId("old");
        when(mongo.findById(restaurantId, Restaurant.class)).thenReturn(r);
        when(mongo.find(any(Query.class), eq(Plan.class)))
                .thenReturn(List.of(plan("old", "Goi cu", false), plan("hidden", "An", false), plan("p2", "Moi", true)));

        List<Map<String, Object>> result = service.catalog(restaurantId);

        assertThat(result).extracting(m -> m.get("name")).containsExactly("Goi cu", "Moi");
    }

    @Test
    void ownerChuaCoNhaHangVanXemDuocDanhMuc() {
        when(mongo.find(any(Query.class), eq(Plan.class))).thenReturn(List.of(plan("p1", "Co ban", true)));

        List<Map<String, Object>> result = service.catalog(null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).get("isCurrent")).isEqualTo(false);
    }

    @Test
    void duongDanDanhMucLuonDuocPhepKhiGoiHetHan() {
        assertThat(PlanGuardInterceptor.ALWAYS_ALLOWED).contains("/api/plans");
    }
}
