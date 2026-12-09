package com.dineaura.restaurant.dto;

import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.io.IOException;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.math.BigDecimal;

public record RestaurantProfileRequest(
        @StrictText @NotBlank(groups = Create.class) @Size(max = 120)
        @Pattern(regexp = "(?Us).*\\S.*", message = "must not be blank")
        @Schema(description = "Required on create. Updating the name regenerates an omitted slug.",
                example = "Bếp Nhà") String name,
        @StrictText @Pattern(regexp = SLUG)
        @Schema(description = "Unique URL slug. Generated from the name when omitted.", example = "bep-nha")
        String slug,
        @StrictText @Schema(format = "uri", example = "https://example.com/logo.png") String logoLink,
        @Valid BankAccountRequest defaultBankAccount,
        @Valid SettingsRequest settings) {

    public static final String SLUG = "[a-z0-9]+(?:-[a-z0-9]+)*";

    public interface Create {}

    public record BankAccountRequest(
            @StrictText String bankName,
            @StrictText String accountName,
            @StrictText @Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String accountNumber) {}

    public record SettingsRequest(
            @StrictText @Schema(example = "VND") String currency,
            @StrictText @Schema(example = "Asia/Ho_Chi_Minh") String timezone,
            @DecimalMin("0") @DecimalMax("100") @JsonDeserialize(using = StrictDecimal.class)
            @Schema(example = "10") BigDecimal taxRate) {}

    @JacksonAnnotationsInside
    @JsonDeserialize(using = StrictString.class)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface StrictText {}

    public static final class StrictString extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                throw JsonMappingException.from(parser, "Expected a JSON string");
            }
            return parser.getText();
        }
    }

    public static final class StrictDecimal extends JsonDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.currentToken().isNumeric()) {
                throw JsonMappingException.from(parser, "Expected a JSON number");
            }
            return parser.getDecimalValue();
        }
    }
}
