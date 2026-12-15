package com.dineaura.room;

import com.dineaura.common.ApiResponse;
import com.dineaura.common.BulkChange;
import com.dineaura.common.RoomTableError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping(value = "/api/rooms", produces = APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Room")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or ObjectId",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Missing or invalid JWT",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Role or subscription denied",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Resource unavailable in the accessible scope",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "State, subscription or concurrent write conflict",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Unexpected server error",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "MongoDB unavailable",
                content = @Content(schema = @Schema(implementation = RoomTableError.class)))
})
public class RoomController {
    private static final String MANAGE = "hasAnyRole('OWNER','MANAGER')";
    private static final String READ = "hasAnyRole('OWNER','MANAGER','STAFF')";
    private static final String OK =
            "{\"code\":200,\"success\":true,\"message\":\"Success\",\"data\":";
    private static final String COUNTS =
            "{\"code\":200,\"success\":true,\"message\":\"Success\",\"data\":{\"matchedCount\":1,\"modifiedCount\":1}}";
    private static final String ROOM =
            "{\"_id\":\"6748762d9758a962e4dfbd82\",\"id\":\"6748762d9758a962e4dfbd82\",\"restaurantId\":\"6748762d9758a962e4dfbd80\",\"branchId\":\"6748762d9758a962e4dfbd81\",\"name\":\"Terrace\",\"numberOfTable\":0,\"isActive\":true,\"isSeed\":false,\"createdAt\":\"2026-01-01T08:00:00Z\",\"updatedAt\":\"2026-01-01T08:00:00Z\"}";
    private static final String RENAMED_ROOM =
            "{\"_id\":\"6748762d9758a962e4dfbd82\",\"id\":\"6748762d9758a962e4dfbd82\",\"restaurantId\":\"6748762d9758a962e4dfbd80\",\"branchId\":\"6748762d9758a962e4dfbd81\",\"name\":\"Patio\",\"numberOfTable\":0,\"isActive\":true,\"isSeed\":false,\"createdAt\":\"2026-01-01T08:00:00Z\",\"updatedAt\":\"2026-01-01T08:00:00Z\"}";
    private static final String INACTIVE_ROOM =
            "{\"_id\":\"6748762d9758a962e4dfbd82\",\"id\":\"6748762d9758a962e4dfbd82\",\"restaurantId\":\"6748762d9758a962e4dfbd80\",\"branchId\":\"6748762d9758a962e4dfbd81\",\"name\":\"Terrace\",\"numberOfTable\":0,\"isActive\":false,\"isSeed\":false,\"createdAt\":\"2026-01-01T08:00:00Z\",\"updatedAt\":\"2026-01-01T08:00:00Z\"}";
    private final RoomService rooms;
    private final RoomImportService imports;

    @GetMapping("/")
    @PreAuthorize(READ)
    @Operation(summary = "List rooms", description = "Lists rooms in accessible branches, with an optional branch filter.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = RoomsBody.class),
                    examples = @ExampleObject(value = OK + "[" + ROOM + "]}")))
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String branchId) {
        return ApiResponse.ok(rooms.list(branchId));
    }

    @PostMapping(value = "/", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(MANAGE)
    @Operation(summary = "Create room", description = "Creates an empty room in a verified active branch. A manager assigned to one branch may omit branchId.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = RoomBody.class),
                    examples = @ExampleObject(value = OK + ROOM + "}")))
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody RoomRequest.Create request) {
        return ApiResponse.ok(rooms.create(request));
    }

    @PostMapping(value = "/import", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(MANAGE)
    @Operation(summary = "Import rooms and tables", description = "Creates validated rooms and tables together for one accessible active branch.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Imported rooms",
            content = @Content(schema = @Schema(implementation = RoomsBody.class)))
    public ResponseEntity<Map<String, Object>> importRooms(@Valid @RequestBody RoomImportRequest request) {
        return ApiResponse.ok(imports.importRooms(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize(MANAGE)
    @Operation(summary = "List rooms by branch", description = "Lists rooms for the specified accessible branch, including inactive rooms.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = RoomsBody.class),
                    examples = @ExampleObject(value = OK + "[" + ROOM + "]}")))
    public ResponseEntity<Map<String, Object>> byBranch(
            @Parameter(description = "Branch ObjectId", example = "6748762d9758a962e4dfbd81")
            @PathVariable("id") String branchId) {
        return ApiResponse.ok(rooms.list(branchId));
    }

    @PutMapping(value = "/{id}", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(MANAGE)
    @Operation(summary = "Rename room", description = "Updates the name of a room in the caller's branch scope.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = RoomBody.class),
                    examples = @ExampleObject(value = OK + RENAMED_ROOM + "}")))
    public ResponseEntity<Map<String, Object>> rename(
            @Parameter(description = "Room ObjectId", example = "6748762d9758a962e4dfbd82")
            @PathVariable("id") String roomId,
            @Valid @RequestBody RoomRequest.Rename request) {
        return ApiResponse.ok(rooms.rename(roomId, request));
    }

    @PutMapping("/{roomId}/deactive")
    @PreAuthorize(MANAGE)
    @Operation(summary = "Deactivate room", description = "Sets the room's isActive flag to false.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = RoomBody.class),
                    examples = @ExampleObject(value = OK + INACTIVE_ROOM + "}")))
    public ResponseEntity<Map<String, Object>> deactivate(@PathVariable String roomId) {
        return ApiResponse.ok(rooms.status(roomId, false));
    }

    @PutMapping("/{roomId}/active")
    @PreAuthorize(MANAGE)
    @Operation(summary = "Activate room", description = "Sets the room's isActive flag to true.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = RoomBody.class),
                    examples = @ExampleObject(value = OK + ROOM + "}")))
    public ResponseEntity<Map<String, Object>> activate(@PathVariable String roomId) {
        return ApiResponse.ok(rooms.status(roomId, true));
    }

    @PutMapping(value = "/bulk-deactive", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(MANAGE)
    @Operation(summary = "Deactivate rooms", description = "Validates all unique room IDs before setting isActive to false and returning the matched and modified counts.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = RoomBulkBody.class),
                    examples = @ExampleObject(value = COUNTS)))
    public ResponseEntity<Map<String, Object>> bulk(@Valid @RequestBody RoomRequest.Bulk request) {
        return ApiResponse.ok(rooms.deactivate(request));
    }

    public record RoomBody(int code, boolean success, String message, RoomResponse data) {}
    public record RoomsBody(int code, boolean success, String message, List<RoomResponse> data) {}
    public record RoomBulkBody(int code, boolean success, String message, BulkChange data) {}
}
