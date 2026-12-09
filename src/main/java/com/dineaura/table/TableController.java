package com.dineaura.table;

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
@RequestMapping(value = "/api/tables", produces = APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Table")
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
public class TableController {
    private static final String MANAGE = "hasAnyRole('OWNER','MANAGER')";
    private static final String OPERATE = "hasAnyRole('OWNER','MANAGER','STAFF')";
    private static final String OK =
            "{\"code\":200,\"success\":true,\"message\":\"Success\",\"data\":";
    private static final String COUNTS =
            "{\"code\":200,\"success\":true,\"message\":\"Success\",\"data\":{\"matchedCount\":1,\"modifiedCount\":1}}";
    private static final String CREATED =
            "{\"code\":201,\"success\":true,\"message\":\"Created\",\"data\":";
    private static final String TABLE =
            "{\"_id\":\"6748762d9758a962e4dfbd83\",\"id\":\"6748762d9758a962e4dfbd83\",\"restaurantId\":\"6748762d9758a962e4dfbd80\",\"branchId\":\"6748762d9758a962e4dfbd81\",\"roomId\":\"6748762d9758a962e4dfbd82\",\"name\":\"T01\",\"capacity\":4,\"isAvailable\":true,\"isActive\":true,\"isSeed\":false,\"createdAt\":\"2026-01-01T08:00:00Z\",\"updatedAt\":\"2026-01-01T08:00:00Z\"}";
    private static final String INACTIVE_TABLE =
            "{\"_id\":\"6748762d9758a962e4dfbd83\",\"id\":\"6748762d9758a962e4dfbd83\",\"restaurantId\":\"6748762d9758a962e4dfbd80\",\"branchId\":\"6748762d9758a962e4dfbd81\",\"roomId\":\"6748762d9758a962e4dfbd82\",\"name\":\"T01\",\"capacity\":4,\"isAvailable\":true,\"isActive\":false,\"isSeed\":false,\"createdAt\":\"2026-01-01T08:00:00Z\",\"updatedAt\":\"2026-01-01T08:00:00Z\"}";
    private static final String RESERVED_TABLE =
            "{\"_id\":\"6748762d9758a962e4dfbd83\",\"id\":\"6748762d9758a962e4dfbd83\",\"restaurantId\":\"6748762d9758a962e4dfbd80\",\"branchId\":\"6748762d9758a962e4dfbd81\",\"roomId\":\"6748762d9758a962e4dfbd82\",\"name\":\"T01\",\"capacity\":4,\"isAvailable\":false,\"isActive\":true,\"isSeed\":false,\"createdAt\":\"2026-01-01T08:00:00Z\",\"updatedAt\":\"2026-01-01T08:00:00Z\"}";
    private static final String GROUPS =
            "[{\"id\":\"6748762d9758a962e4dfbd82\",\"roomName\":\"Terrace\",\"numberOfTable\":1,\"tables\":[{\"_id\":\"6748762d9758a962e4dfbd83\",\"id\":\"6748762d9758a962e4dfbd83\",\"restaurantId\":\"6748762d9758a962e4dfbd80\",\"branchId\":\"6748762d9758a962e4dfbd81\",\"roomId\":\"6748762d9758a962e4dfbd82\",\"name\":\"T01\",\"capacity\":4,\"isAvailable\":true,\"isActive\":true,\"isSeed\":false,\"createdAt\":\"2026-01-01T08:00:00Z\",\"updatedAt\":\"2026-01-01T08:00:00Z\",\"priority\":1}]}]";
    private static final String SESSION =
            "{\"_id\":\"6748762d9758a962e4dfbd84\",\"id\":\"6748762d9758a962e4dfbd84\",\"restaurantId\":\"6748762d9758a962e4dfbd80\",\"branchId\":\"6748762d9758a962e4dfbd81\",\"tableId\":\"6748762d9758a962e4dfbd83\",\"priority\":1,\"endedAt\":null,\"createdAt\":\"2026-01-01T08:00:00Z\",\"updatedAt\":\"2026-01-01T08:00:00Z\"}";
    private final TableService tables;

    @GetMapping("/")
    @PreAuthorize(OPERATE)
    @Operation(summary = "List tables grouped by room", description = "Groups tables in accessible branches by room. Use branchId to filter. Priority comes from the open guest session.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = GroupsBody.class),
                    examples = @ExampleObject(value = OK + GROUPS + "}")))
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String branchId) {
        return ApiResponse.ok(tables.grouped(branchId));
    }

    @PostMapping(value = "/", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(MANAGE)
    @Operation(summary = "Create table", description = "Creates a table in an active room. If supplied, branchId must match the room's branch.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Created",
            content = @Content(schema = @Schema(implementation = TableBody.class),
                    examples = @ExampleObject(value = CREATED + TABLE + "}")))
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody TableRequest.Create request) {
        return ApiResponse.created(tables.create(request));
    }

    @PutMapping(value = "/change-room", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(MANAGE)
    @Operation(summary = "Move tables to a room", description = "Validates all table IDs before moving them to an active room in the same branch.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = TableBulkBody.class),
                    examples = @ExampleObject(value = COUNTS)))
    public ResponseEntity<Map<String, Object>> move(@Valid @RequestBody TableRequest.ChangeRoom request) {
        return ApiResponse.ok(tables.move(request));
    }

    @PutMapping(value = "/change-availability", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OPERATE)
    @Operation(summary = "Change table availability", description = "Sets isAvailable. Reserving opens a guest session and releasing checks for active order items before closing it.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = TableBody.class),
                    examples = @ExampleObject(value = OK + RESERVED_TABLE + "}")))
    public ResponseEntity<Map<String, Object>> availability(@Valid @RequestBody TableRequest.Availability request) {
        return ApiResponse.ok(tables.availability(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize(OPERATE)
    @Operation(summary = "List tables by room", description = "Returns the tables assigned to the specified accessible room.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = TablesBody.class),
                    examples = @ExampleObject(value = OK + "[" + TABLE + "]}")))
    public ResponseEntity<Map<String, Object>> byRoom(
            @Parameter(description = "Room ObjectId", example = "6748762d9758a962e4dfbd82")
            @PathVariable("id") String roomId) {
        return ApiResponse.ok(tables.byRoom(roomId));
    }

    @PutMapping(value = "/{id}", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(MANAGE)
    @Operation(summary = "Update table", description = "Updates supplied name, capacity, active flag or room. Room changes stay within the same branch.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = TableBody.class),
                    examples = @ExampleObject(value = OK + TABLE + "}")))
    public ResponseEntity<Map<String, Object>> edit(
            @Parameter(description = "Table ObjectId", example = "6748762d9758a962e4dfbd83")
            @PathVariable("id") String tableId,
            @Valid @RequestBody TableRequest.Edit request) {
        return ApiResponse.ok(tables.edit(tableId, request));
    }

    @PutMapping("/{tableId}/deactive")
    @PreAuthorize(OPERATE)
    @Operation(summary = "Deactivate table", description = "Sets isActive to false for a table in an accessible branch.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = TableBody.class),
                    examples = @ExampleObject(value = OK + INACTIVE_TABLE + "}")))
    public ResponseEntity<Map<String, Object>> deactivate(@PathVariable String tableId) {
        return ApiResponse.ok(tables.status(tableId, false));
    }

    @PutMapping(value = "/bulk-deactive", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(MANAGE)
    @Operation(summary = "Deactivate tables", description = "Validates all unique table IDs before setting isActive to false and returning the matched and modified counts.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = TableBulkBody.class),
                    examples = @ExampleObject(value = COUNTS)))
    public ResponseEntity<Map<String, Object>> bulk(@Valid @RequestBody TableRequest.Bulk request) {
        return ApiResponse.ok(tables.deactivate(request));
    }

    @PutMapping("/{tableId}/active")
    @PreAuthorize(OPERATE)
    @Operation(summary = "Activate table", description = "Sets isActive to true for a table in an accessible branch.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = TableBody.class),
                    examples = @ExampleObject(value = OK + TABLE + "}")))
    public ResponseEntity<Map<String, Object>> activate(@PathVariable String tableId) {
        return ApiResponse.ok(tables.status(tableId, true));
    }

    @PutMapping(value = "/{tableId}/priority", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OPERATE)
    @Operation(summary = "Update table priority", description = "Stores a numeric priority on the open guest session and creates one when needed.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Success",
            content = @Content(schema = @Schema(implementation = SessionBody.class),
                    examples = @ExampleObject(value = OK + SESSION + "}")))
    public ResponseEntity<Map<String, Object>> priority(@PathVariable String tableId,
            @Valid @RequestBody TableRequest.Priority request) {
        return ApiResponse.ok(tables.priority(tableId, request));
    }

    public record TableBody(int code, boolean success, String message, TableResponse data) {}
    public record TablesBody(int code, boolean success, String message, List<TableResponse> data) {}
    public record GroupsBody(int code, boolean success, String message, List<TableResponse.RoomGroup> data) {}
    public record TableBulkBody(int code, boolean success, String message, BulkChange data) {}
    public record SessionBody(int code, boolean success, String message, TableResponse.Session data) {}
}
