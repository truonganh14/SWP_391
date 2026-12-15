package com.dineaura.room;

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.RoomTableAccess;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.table.Table;
import com.dineaura.table.TableStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
@Slf4j
public class RoomImportService {
    private static final String RIGHT = "manage_room";
    private static final int MAX_TABLES = 500;

    private final RoomTableAccess access;
    private final BranchMutationLock mutations;
    private final MongoTemplate mongo;
    private final TableStatusService tableStatus;
    private final AuditLogWriter auditLogs;

    public List<RoomResponse> importRooms(RoomImportRequest request) {
        TenantContext tenant = access.context(RIGHT);
        List<PreparedArea> prepared = prepare(request);
        Branch branch = access.createBranch(tenant, request.branchId());
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            branch = access.branch(branch.getId());
            if (!Boolean.TRUE.equals(branch.getIsActive())) {
                throw ApiException.conflict("BRANCH_INACTIVE", "The branch is inactive.");
            }
            Set<String> existingRoomNames = mongo.find(query(where("restaurantId").is(branch.getRestaurantId())
                            .and("branchId").is(branch.getId())), Room.class).stream()
                    .map(room -> normalize(room.getName())).collect(java.util.stream.Collectors.toSet());
            if (prepared.stream().anyMatch(area -> existingRoomNames.contains(normalize(area.name())))) {
                throw ApiException.badRequest("VALIDATION_ERROR", "A room with this name already exists in the branch.");
            }

            List<Room> rooms = new ArrayList<>(prepared.size());
            List<Table> tables = new ArrayList<>();
            for (PreparedArea area : prepared) {
                Room room = new Room();
                room.setId(new ObjectId().toHexString());
                room.setRestaurantId(branch.getRestaurantId());
                room.setBranchId(branch.getId());
                room.setName(area.name());
                room.setNumberOfTable(area.tables().size());
                room.setIsSeed(false);
                rooms.add(room);
                for (RoomImportRequest.TableRow row : area.tables()) {
                    Table table = new Table();
                    table.setId(new ObjectId().toHexString());
                    table.setRestaurantId(branch.getRestaurantId());
                    table.setBranchId(branch.getId());
                    table.setRoomId(room.getId());
                    table.setName(row.name().strip());
                    table.setCapacity(row.capacity());
                    table.setIsSeed(false);
                    tables.add(table);
                }
            }

            lease.checkpoint();
            try {
                mongo.insertAll(rooms);
                lease.checkpoint();
                mongo.insertAll(tables);
            } catch (RuntimeException failure) {
                rollbackImport(rooms, tables, tenant.restaurantId(), branch.getId());
                throw failure;
            }

            for (Table table : tables) tableStatus.publishTableCreated(table);
            auditLogs.record(tenant, branch, "room", "ROOM_TABLES_IMPORTED",
                    "Nhập " + rooms.size() + " khu vực và " + tables.size() + " bàn vào chi nhánh.",
                    "room", null, "Nhập khu vực và bàn", java.util.Map.of(),
                    java.util.Map.of("Số khu vực", rooms.size(), "Số bàn", tables.size()));
            return rooms.stream().map(room -> RoomResponse.from(room, room.getNumberOfTable())).toList();
        }
    }

    private static List<PreparedArea> prepare(RoomImportRequest request) {
        if (request.areas().stream().mapToInt(area -> area.tables().size()).sum() > MAX_TABLES) {
            throw ApiException.badRequest("ROOM_IMPORT_LIMIT_EXCEEDED", "An import can contain at most 500 tables.");
        }
        Set<String> areaNames = new HashSet<>();
        List<PreparedArea> prepared = new ArrayList<>();
        for (RoomImportRequest.Area area : request.areas()) {
            String name = area.name().strip();
            if (!areaNames.add(normalize(name))) {
                throw ApiException.badRequest("DUPLICATE_ROOM_NAME_IN_IMPORT", "The import contains a duplicate room name.");
            }
            Set<String> tableNames = new HashSet<>();
            for (RoomImportRequest.TableRow table : area.tables()) {
                if (!tableNames.add(normalize(table.name().strip()))) {
                    throw ApiException.badRequest("DUPLICATE_TABLE_NAME_IN_IMPORT", "A room contains a duplicate table name.");
                }
            }
            prepared.add(new PreparedArea(name, area.tables()));
        }
        return prepared;
    }

    private void rollbackImport(List<Room> rooms, List<Table> tables, String restaurantId, String branchId) {
        try {
            List<String> tableIds = tables.stream().map(Table::getId).toList();
            if (!tableIds.isEmpty()) {
                mongo.remove(query(where("id").in(tableIds).and("restaurantId").is(restaurantId)
                        .and("branchId").is(branchId)), Table.class);
            }
            List<String> roomIds = rooms.stream().map(Room::getId).toList();
            if (!roomIds.isEmpty()) {
                mongo.remove(query(where("id").in(roomIds).and("restaurantId").is(restaurantId)
                        .and("branchId").is(branchId)), Room.class);
            }
        } catch (RuntimeException rollbackFailure) {
            log.error("Failed to roll back an incomplete room/table import for branch {}", branchId, rollbackFailure);
        }
    }

    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    private record PreparedArea(String name, List<RoomImportRequest.TableRow> tables) {}
}
