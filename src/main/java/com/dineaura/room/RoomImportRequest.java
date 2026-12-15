package com.dineaura.room;

import com.dineaura.restaurant.dto.RestaurantProfileRequest.StrictText;
import com.dineaura.table.TableRequest;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(name = "RoomImportRequest")
public record RoomImportRequest(
        @StrictText @NotBlank @Schema(example = "6748762d9758a962e4dfbd81") String branchId,
        @NotEmpty @Size(max = 50) List<@Valid Area> areas) {

    @Schema(name = "RoomImportArea")
    public record Area(
            @StrictText @NotBlank @Size(max = 120) String name,
            @NotEmpty @Size(max = 100) List<@Valid TableRow> tables) {}

    @Schema(name = "RoomImportTable")
    public record TableRow(
            @StrictText @NotBlank @Size(max = 120) String name,
            @JsonDeserialize(using = TableRequest.StrictInteger.class)
            @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Positive Integer capacity) {}
}
