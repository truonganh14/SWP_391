package com.dineaura.restaurant.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import static com.dineaura.restaurant.dto.RestaurantProfileRequest.StrictText;

public record DefaultBankAccountRequest(
        @StrictText @NotBlank @Size(max = 120) @Schema(example = "Ngân hàng mẫu") String bankName,
        @StrictText @NotBlank @Size(min = 2, max = 120) @Schema(example = "NGUYEN VAN A") String accountName,
        @StrictText @NotBlank @Pattern(regexp = "[0-9]{6,20}", message = "must contain 6 to 20 digits")
        @Schema(example = "001234567890", accessMode = Schema.AccessMode.WRITE_ONLY) String accountNumber,
        @StrictText @Pattern(regexp = "[0-9]{6}", message = "must be a six-digit bank BIN")
        @Schema(description = "Optional VietQR bank BIN", example = "970400") String bankPin,
        @StrictText @Size(max = 4096) @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @Schema(description = "Optional write-only Casso credential. Omission preserves the stored token.",
                accessMode = Schema.AccessMode.WRITE_ONLY) String cassoSecretToken) {

    public DefaultBankAccountRequest {
        bankName = strip(bankName);
        accountName = strip(accountName);
        accountNumber = strip(accountNumber);
        bankPin = strip(bankPin);
        cassoSecretToken = strip(cassoSecretToken);
    }

    // Cắt khoảng trắng hai đầu chuỗi nếu giá trị khác null
    private static String strip(String value) {
        return value == null ? null : value.strip();
    }

    // Ẩn dữ liệu nhạy cảm khi in chuỗi đại diện của request tài khoản mặc định
    @Override public String toString() { return "DefaultBankAccountRequest[redacted]"; }
}
