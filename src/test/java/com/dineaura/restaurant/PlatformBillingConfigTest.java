package com.dineaura.restaurant;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** WF1 - tai khoan nhan tien mua goi: DB do admin cau hinh uu tien hon bien moi truong. */
class PlatformBillingConfigTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PlatformBillingConfig config = new PlatformBillingConfig(mongo);

    @Test
    void khongCoGiThiChuaCauHinh() {
        var s = config.effective();
        assertThat(s.configured()).isFalse();
    }

    @Test
    void dungBienMoiTruongKhiAdminChuaLuu() {
        ReflectionTestUtils.setField(config, "envBankBin", "970436");
        ReflectionTestUtils.setField(config, "envAccountNumber", "000123456");
        ReflectionTestUtils.setField(config, "envAccountName", "DEMO");
        var s = config.effective();
        assertThat(s.configured()).isTrue();
        assertThat(s.source()).isEqualTo("environment");
    }

    @Test
    void cauHinhCuaAdminTrongDbUuTienHonMoiTruong() {
        ReflectionTestUtils.setField(config, "envBankBin", "970436");
        ReflectionTestUtils.setField(config, "envAccountNumber", "000123456");
        ReflectionTestUtils.setField(config, "envAccountName", "DEMO");
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("platform_settings")))
                .thenReturn(new Document("bankBin", "970422").append("accountNumber", "999888777").append("accountName", "ADMIN"));
        var s = config.effective();
        assertThat(s.source()).isEqualTo("database");
        assertThat(s.accountNumber()).isEqualTo("999888777");
    }

    @Test
    void cauHinhDbHongThiRoiVeMoiTruong() {
        ReflectionTestUtils.setField(config, "envBankBin", "970436");
        ReflectionTestUtils.setField(config, "envAccountNumber", "000123456");
        ReflectionTestUtils.setField(config, "envAccountName", "DEMO");
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("platform_settings")))
                .thenReturn(new Document("bankBin", "abc"));
        assertThat(config.effective().source()).isEqualTo("environment");
    }
}
