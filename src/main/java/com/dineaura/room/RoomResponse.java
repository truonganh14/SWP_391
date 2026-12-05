package com.dineaura.room;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

public record RoomResponse(String id, @JsonProperty("_id") String legacyId, String restaurantId, String branchId,
                           String name, int numberOfTable, Boolean isActive, Boolean isSeed,
                           Instant createdAt, Instant updatedAt) {
    static RoomResponse from(Room room, int count) {
        return new RoomResponse(room.getId(), room.getId(), room.getRestaurantId(), room.getBranchId(), room.getName(),
                count, room.getIsActive(), room.getIsSeed(), room.getCreatedAt(), room.getUpdatedAt());
    }
}
