package com.dineaura.plan;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** WF1 - chi muc duy nhat chan hai yeu cau PENDING cung luc (BR1-17). */
class PlanIndexesTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final IndexOperations ops = mock(IndexOperations.class);

    @Test
    void taoChiMucDuyNhatChiApDungChoYeuCauPending() {
        when(mongo.indexOps(PlanPurchaseRequest.class)).thenReturn(ops);

        new PlanIndexes(mongo).ensure();

        ArgumentCaptor<IndexDefinition> index = ArgumentCaptor.forClass(IndexDefinition.class);
        verify(ops).ensureIndex(index.capture());
        String options = index.getValue().getIndexOptions().toString();
        assertThat(options).contains("uq_one_pending_per_restaurant").contains("unique").contains("PENDING");
        assertThat(index.getValue().getIndexKeys().toString()).contains("restaurantId");
    }

    @Test
    void loiTaoChiMucKhongLamHongKhoiDong() {
        when(mongo.indexOps(PlanPurchaseRequest.class)).thenReturn(ops);
        doThrow(new IllegalStateException("co du lieu trung")).when(ops).ensureIndex(org.mockito.ArgumentMatchers.any());

        assertThatCode(() -> new PlanIndexes(mongo).ensure()).doesNotThrowAnyException();
    }
}
