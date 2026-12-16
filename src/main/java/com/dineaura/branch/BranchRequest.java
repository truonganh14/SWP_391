package com.dineaura.branch;

import com.dineaura.restaurant.dto.RestaurantProfileRequest.StrictText;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.io.IOException;
import java.util.List;

public record BranchRequest(
        @StrictText @NotBlank(groups = Create.class) @Pattern(regexp = NON_BLANK)
        @Schema(example = "Riverside") String name,
        @StrictText @NotBlank(groups = Create.class) @Pattern(regexp = NON_BLANK)
        @Schema(example = "18 Nguyen Hue, Ho Chi Minh City") String address,
        @StrictText @NotBlank(groups = Create.class) @Pattern(regexp = "\\+?[0-9](?:[0-9 .()-]*[0-9])?")
        @Schema(example = "0901234567") String phone,
        @NotEmpty(groups = Create.class) List<@NotNull @Valid Hours> openningHours,
        @Valid Bank customBankAccount,
        @JsonDeserialize(using = StrictBoolean.class) Boolean autoAssignNewMenuItems) {

    public BranchRequest(String name, String address, String phone, List<Hours> openningHours,
                         Bank customBankAccount) {
        this(name, address, phone, openningHours, customBankAccount, null);
    }

    private static final String NON_BLANK = "(?Us).*\\S.*";
    private static final String TIME = "([01]?[0-9]|2[0-3]):[0-5][0-9]";

    public interface Create {}

    public record Hours(
            @StrictText @NotNull @Pattern(regexp = "Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday")
            @Schema(example = "Monday") String dayOfWeek,
            @StrictText @NotNull @Pattern(regexp = TIME) @Schema(example = "09:00") String openTime,
            @StrictText @NotNull @Pattern(regexp = TIME) @Schema(example = "18:00") String closeTime) {

        OpeningHour toModel() {
            OpeningHour hours = new OpeningHour();
            hours.setDayOfWeek(DayOfWeek.valueOf(dayOfWeek));
            hours.setOpenTime(openTime);
            hours.setCloseTime(closeTime);
            return hours;
        }
    }

    public record Bank(
            @StrictText @Pattern(regexp = NON_BLANK) @Schema(example = "Bank A") String bankName,
            @StrictText @Pattern(regexp = NON_BLANK) @Schema(example = "DineAura") String accountName,
            @StrictText @Pattern(regexp = NON_BLANK) @Schema(accessMode = Schema.AccessMode.WRITE_ONLY)
            String accountNumber) {}

    public record Assignment(
            @StrictText @NotBlank @Schema(example = "6748762d9758a962e4dfbd81") String branchId,
            @StrictText @NotBlank @Schema(example = "6748762d9758a962e4dfbd82") String managerId) {}

    public record Status(
            @JsonDeserialize(using = StrictBoolean.class) @NotNull @Schema(example = "false") Boolean isActive) {}

    public static final class StrictBoolean extends JsonDeserializer<Boolean> {
        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_TRUE) && !parser.hasToken(JsonToken.VALUE_FALSE)) {
                throw JsonMappingException.from(parser, "Expected a JSON boolean");
            }
            return parser.getBooleanValue();
        }
    }
}
