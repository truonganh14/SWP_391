package com.dineaura.common;

import io.swagger.v3.oas.annotations.media.Schema;

/** OpenAPI schema for the error envelope written by ApiResponse. */
public record RoomTableError(
        @Schema(example = "404") int code,
        @Schema(example = "false") boolean success,
        @Schema(example = "Resource not found in the accessible scope.") String message,
        @Schema(nullable = true) Object data,
        @Schema(example = "ROOM_NOT_FOUND") String errorCode) {}
