package com.dineaura.restaurant;

import com.dineaura.common.ApiException;
import com.dineaura.restaurant.dto.RestaurantProfileRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RestaurantServiceTest {
    @Test
    void generatesSlugFromVietnameseNameOrUsesExplicitSlug() {
        assertThat(RestaurantService.resolveSlug(null, " Đèn & Bếp Nhà ")).isEqualTo("den-bep-nha");
        assertThat(RestaurantService.resolveSlug("bep-nha-2", "Bếp Nhà")).isEqualTo("bep-nha-2");
        assertThat(RestaurantService.resolveSlug(null, null)).isNull();
        assertThatThrownBy(() -> RestaurantService.resolveSlug(null, "🍲"))
                .isInstanceOf(ApiException.class).hasMessageContaining("Supply a slug");
    }

    @Test
    void validatesHttpLogoCurrencyAndIanaZone() {
        var valid = new RestaurantProfileRequest.SettingsRequest("USD", "America/New_York", null);
        RestaurantService.validateDetails(new RestaurantProfileRequest(null, null, "https://example.org/logo", null, valid));

        assertThatThrownBy(() -> RestaurantService.validateDetails(
                new RestaurantProfileRequest(null, null, "file:///logo.png", null, null)))
                .isInstanceOf(ApiException.class).hasMessageContaining("HTTP or HTTPS");
        assertThatThrownBy(() -> RestaurantService.validateDetails(new RestaurantProfileRequest(null, null, null, null,
                new RestaurantProfileRequest.SettingsRequest("ZZZ", null, null))))
                .isInstanceOf(ApiException.class).hasMessageContaining("ISO 4217");
        assertThatThrownBy(() -> RestaurantService.validateDetails(new RestaurantProfileRequest(null, null, null, null,
                new RestaurantProfileRequest.SettingsRequest(null, "Asia/NoSuchCity", null))))
                .isInstanceOf(ApiException.class).hasMessageContaining("IANA");
    }
}
