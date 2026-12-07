package com.dineaura.table;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

public record TableResponse(String id, @JsonProperty("_id") String legacyId, String restaurantId, String branchId,
                            String roomId, String name, Integer capacity, Boolean isAvailable, Boolean isActive,
                            Boolean isSeed, Instant createdAt, Instant updatedAt,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean isDeleted,
                            @JsonInclude(JsonInclude.Include.NON_NULL)
                            @Schema(description = "Priority of the open guest session in grouped table lists")
                            Double priority) {
    static TableResponse from(Table table) {
        return from(table, null);
    }

    static TableResponse from(Table table, Double priority) {
        return new TableResponse(table.getId(), table.getId(), table.getRestaurantId(), table.getBranchId(),
                table.getRoomId(), table.getName(), table.getCapacity(), table.getIsAvailable(), table.getIsActive(),
                table.getIsSeed(), table.getCreatedAt(), table.getUpdatedAt(), table.getIsDeleted(), priority);
    }

    public record RoomGroup(String id, String roomName, int numberOfTable, List<TableResponse> tables) {}

    public record Session(String id, @JsonProperty("_id") String legacyId, String restaurantId, String branchId,
                          String tableId, double priority, Instant endedAt, Instant createdAt, Instant updatedAt) {}
}
