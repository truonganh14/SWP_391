package com.dineaura.table;

import com.dineaura.common.ApiResponse;
import com.dineaura.common.RoomTableError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping(value = "/api/branches/{branchId}/table-status", produces = APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Table Status", description = "Snapshot and realtime status APIs for branch tables (WF2-10)")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid ObjectId",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Missing or invalid JWT",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Role or subscription denied",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Branch or table unavailable in the accessible scope",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Unexpected server error",
                content = @Content(schema = @Schema(implementation = RoomTableError.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "MongoDB unavailable",
                content = @Content(schema = @Schema(implementation = RoomTableError.class)))
})
public class TableStatusController {
    private static final String ACCESS = "hasAnyRole('OWNER','MANAGER','STAFF','KDS')";
    private static final String SNAPSHOT_EXAMPLE = """
            {"code":200,"success":true,"message":"Success","data":{"restaurantId":"6748762d9758a962e4dfbd80","branchId":"6748762d9758a962e4dfbd81","branchActive":true,"branchRevision":4,"snapshotAt":"2026-12-08T01:20:00Z","summary":{"totalTables":2,"available":1,"occupied":1,"unavailable":0,"disabled":0},"tables":[{"restaurantId":"6748762d9758a962e4dfbd80","branchId":"6748762d9758a962e4dfbd81","roomId":"6748762d9758a962e4dfbd82","roomName":"Main Hall","roomActive":true,"tableId":"6748762d9758a962e4dfbd83","tableName":"T01","capacity":4,"tableStatus":"OCCUPIED","isActive":true,"isAvailable":false,"guestSessionId":"6748762d9758a962e4dfbd90","guestSessionOpen":true,"guestSessionOpenedAt":"2026-12-08T01:15:00Z","priority":0.0,"version":2,"updatedAt":"2026-12-08T01:15:00Z"}]}}
            """;
    private static final String TABLE_ITEM_EXAMPLE = """
            {"code":200,"success":true,"message":"Success","data":{"restaurantId":"6748762d9758a962e4dfbd80","branchId":"6748762d9758a962e4dfbd81","roomId":"6748762d9758a962e4dfbd82","roomName":"Main Hall","roomActive":true,"tableId":"6748762d9758a962e4dfbd83","tableName":"T01","capacity":4,"tableStatus":"AVAILABLE","isActive":true,"isAvailable":true,"guestSessionId":null,"guestSessionOpen":false,"guestSessionOpenedAt":null,"priority":0.0,"version":1,"updatedAt":"2026-12-08T01:15:00Z"}}
            """;

    private final TableStatusService tableStatusService;

    @GetMapping
    @PreAuthorize(ACCESS)
    @Operation(
            summary = "Get branch table status snapshot",
            description = "Returns the verified operational status of all tables in an accessible branch along with branchRevision and per-table version for realtime reconciliation. Never returns guest tokens."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200", description = "Branch table status snapshot",
            content = @Content(schema = @Schema(implementation = SnapshotBody.class),
                    examples = @ExampleObject(value = SNAPSHOT_EXAMPLE))
    )
    public ResponseEntity<Map<String, Object>> snapshot(
            @Parameter(description = "Branch ObjectId", example = "6748762d9758a962e4dfbd81")
            @PathVariable String branchId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.body(HttpStatus.OK, "Success", tableStatusService.snapshot(branchId)));
    }

    @GetMapping("/{tableId}")
    @PreAuthorize(ACCESS)
    @Operation(
            summary = "Get current status of a single table",
            description = "Returns the verified operational status and open guest session reference (without guest tokens) of one table within an accessible branch."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200", description = "Single table status",
            content = @Content(schema = @Schema(implementation = TableItemBody.class),
                    examples = @ExampleObject(value = TABLE_ITEM_EXAMPLE))
    )
    public ResponseEntity<Map<String, Object>> singleTable(
            @Parameter(description = "Branch ObjectId", example = "6748762d9758a962e4dfbd81")
            @PathVariable String branchId,
            @Parameter(description = "Table ObjectId", example = "6748762d9758a962e4dfbd83")
            @PathVariable String tableId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.body(HttpStatus.OK, "Success", tableStatusService.tableStatus(branchId, tableId)));
    }

    public record SnapshotBody(int code, boolean success, String message, TableStatusSnapshotResponse data) {}
    public record TableItemBody(int code, boolean success, String message, TableStatusSnapshotResponse.TableStatusItem data) {}
}
