package com.dineaura.room;

import com.dineaura.restaurant.dto.RestaurantProfileRequest.StrictString;
import com.dineaura.restaurant.dto.RestaurantProfileRequest.StrictText;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public final class RoomRequest {
    private RoomRequest() {}

    @Schema(name = "CreateRoomRequest")
    public record Create(@StrictText @Schema(example = "6748762d9758a962e4dfbd81") String branchId,
                         @StrictText @NotBlank @Schema(example = "Terrace") String name) {}

    @Schema(name = "RenameRoomRequest")
    public record Rename(@StrictText @NotBlank @Schema(example = "Patio") String name) {}

    @Schema(name = "BulkDeactivateRoomsRequest")
    public record Bulk(@NotEmpty @JsonDeserialize(contentUsing = StrictString.class)
                       @Schema(example = "[\"6748762d9758a962e4dfbd82\"]") List<@NotBlank String> roomIds) {}
}
