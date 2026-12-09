package com.dineaura.table;

import com.dineaura.branch.BranchRequest.StrictBoolean;
import com.dineaura.restaurant.dto.RestaurantProfileRequest.StrictDecimal;
import com.dineaura.restaurant.dto.RestaurantProfileRequest.StrictString;
import com.dineaura.restaurant.dto.RestaurantProfileRequest.StrictText;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

public final class TableRequest {
    private static final String BRANCH = "6748762d9758a962e4dfbd81";
    private static final String ROOM = "6748762d9758a962e4dfbd82";
    private static final String TABLE = "6748762d9758a962e4dfbd83";

    private TableRequest() {}

    @Schema(name = "CreateTableRequest")
    public record Create(@StrictText @NotBlank @Schema(example = ROOM) String roomId,
                         @StrictText @Schema(example = BRANCH) String branchId,
                         @StrictText @NotBlank @Schema(example = "T01") String name,
                         @JsonDeserialize(using = StrictInteger.class) @NotNull @Positive @Schema(example = "4")
                         Integer capacity) {}

    @Schema(name = "UpdateTableRequest")
    public record Edit(@StrictText @Pattern(regexp = "(?Us).*\\S.*") @Schema(example = "T01") String name,
                       @JsonDeserialize(using = StrictInteger.class) @Positive @Schema(example = "4") Integer capacity,
                       @StrictText @Schema(example = ROOM) String roomId,
                       @JsonDeserialize(using = StrictBoolean.class) @Schema(example = "true") Boolean isActive) {}

    @Schema(name = "ChangeTableRoomRequest")
    public record ChangeRoom(@StrictText @NotBlank @Schema(example = ROOM) String roomId,
                             @NotEmpty @JsonDeserialize(contentUsing = StrictString.class)
                             @Schema(example = "[\"" + TABLE + "\"]") List<@NotBlank String> tableIds) {}

    @Schema(name = "ChangeTableAvailabilityRequest")
    public record Availability(@StrictText @NotBlank @Schema(example = TABLE) String tableId,
                               @JsonDeserialize(using = StrictBoolean.class) @NotNull @Schema(example = "false")
                               Boolean isAvailable) {}

    @Schema(name = "BulkDeactivateTablesRequest")
    public record Bulk(@NotEmpty @JsonDeserialize(contentUsing = StrictString.class)
                       @Schema(example = "[\"" + TABLE + "\"]") List<@NotBlank String> tableIds) {}

    @Schema(name = "UpdateTablePriorityRequest")
    public record Priority(@JsonDeserialize(using = StrictDecimal.class) @NotNull @Schema(example = "1")
                           BigDecimal priority) {}

    public static final class StrictInteger extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                throw JsonMappingException.from(parser, "Expected a JSON integer");
            }
            return parser.getIntValue();
        }
    }
}
