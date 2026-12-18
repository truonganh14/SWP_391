package com.dineaura.table;

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.ApiException;
import com.dineaura.common.BulkChange;
import com.dineaura.common.tenant.RoomTableAccess;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.room.Room;
import com.dineaura.room.RoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TableService {
    private static final String RIGHT = "manage_table";
    private final RoomTableAccess access;
    private final RoomRepository rooms;
    private final TableRepository tables;
    private final TableSessions sessions;
    private final BranchMutationLock mutations;
    private final TableStatusService tableStatus;
    private final AuditLogWriter auditLogs;

    public List<TableResponse.RoomGroup> grouped(String branchId) {
        TenantContext tenant = access.context(RIGHT);
        var branches = access.branches(branchId);
        var roomById = rooms.list(tenant, branches).stream().collect(Collectors.toMap(Room::getId, Function.identity()));
        var visible = tables.list(tenant, branches, roomById.keySet()).stream()
                .filter(table -> roomById.get(table.getRoomId()).getBranchId().equals(table.getBranchId())).toList();
        var priorities = sessions.priorities(tenant.restaurantId(), visible);
        return visible.stream().collect(Collectors.groupingBy(Table::getRoomId)).entrySet().stream().map(group -> {
            var members = group.getValue().stream()
                    .map(table -> TableResponse.from(table, priorities.getOrDefault(table.getId(), 0.0))).toList();
            return new TableResponse.RoomGroup(group.getKey(), roomById.get(group.getKey()).getName(),
                    members.size(), members);
        }).toList();
    }

    public List<TableResponse> byRoom(String id) {
        TenantContext tenant = access.context(RIGHT);
        Room room = access.room(id);
        return tables.list(tenant, List.of(room.getBranchId()), List.of(room.getId())).stream()
                .map(TableResponse::from).toList();
    }

    public TableResponse create(TableRequest.Create request) {
        TenantContext tenant = access.context(RIGHT);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Room room = activeRoom(request.roomId());
            if (request.branchId() != null && !access.branch(request.branchId()).getId().equals(room.getBranchId())) {
                throw ApiException.conflict("ROOM_BRANCH_MISMATCH", "The room belongs to a different branch.");
            }
            String name = request.name().strip();
            requireUniqueName(tenant, room.getBranchId(), room.getId(), name, null);
            Table table = new Table();
            table.setRestaurantId(room.getRestaurantId());
            table.setBranchId(room.getBranchId());
            table.setRoomId(room.getId());
            table.setName(name);
            table.setCapacity(request.capacity());
            table.setIsSeed(false);
            lease.checkpoint();
            Table created = tables.insert(table);
            auditLogs.record(tenant, access.branch(created.getBranchId()), "table", "TABLE_CREATED",
                    "Tạo bàn " + created.getName() + ".", "table", created.getId(), created.getName(), Map.of(),
                    snapshot("Tên bàn", created.getName(), "Sức chứa", created.getCapacity(), "Khu vực", room.getName()));
            rooms.reconcileTableCounts(tenant, room.getBranchId(), lease);
            tableStatus.publishTableCreated(created);
            return TableResponse.from(created);
        }
    }

    public TableResponse edit(String id, TableRequest.Edit request) {
        TenantContext tenant = access.context(RIGHT);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Table table = access.table(id);
            Update changes = new Update();
            String updatedName = request.name() == null ? table.getName() : request.name().strip();
            String updatedRoomId = table.getRoomId();
            if (request.name() != null && !request.name().strip().equals(table.getName())) {
                changes.set("name", updatedName);
            }
            if (request.capacity() != null && !request.capacity().equals(table.getCapacity())) {
                changes.set("capacity", request.capacity());
            }
            if (request.isActive() != null && !request.isActive().equals(table.getIsActive())) {
                changes.set("isActive", request.isActive());
            }
            boolean roomChanged = false;
            if (request.roomId() != null) {
                Room destination = activeRoom(request.roomId());
                requireSameBranch(table, destination);
                if (!destination.getId().equals(table.getRoomId())) {
                    updatedRoomId = destination.getId();
                    changes.set("roomId", destination.getId());
                    roomChanged = true;
                }
            }
            if (!updatedName.equals(table.getName()) || roomChanged) {
                requireUniqueName(tenant, table.getBranchId(), updatedRoomId, updatedName, table.getId());
            }
            if (changes.getUpdateObject().isEmpty()) {
                return TableResponse.from(table);
            }
            TableStatus previous = tableStatus.captureSingleTableStatus(table);
            lease.checkpoint();
            Table updated = tables.update(table, changes);
            Map<String, Object> before = new LinkedHashMap<>();
            Map<String, Object> after = new LinkedHashMap<>();
            if (!Objects.equals(table.getName(), updated.getName())) { before.put("Tên bàn", table.getName()); after.put("Tên bàn", updated.getName()); }
            if (!Objects.equals(table.getCapacity(), updated.getCapacity())) { before.put("Sức chứa", table.getCapacity()); after.put("Sức chứa", updated.getCapacity()); }
            if (!Objects.equals(table.getIsActive(), updated.getIsActive())) { before.put("Trạng thái", table.getIsActive()); after.put("Trạng thái", updated.getIsActive()); }
            if (roomChanged) { before.put("Khu vực", access.room(table.getRoomId()).getName()); after.put("Khu vực", access.room(updated.getRoomId()).getName()); }
            auditLogs.record(tenant, access.branch(updated.getBranchId()), "table", "TABLE_UPDATED",
                    "Cập nhật thông tin bàn " + updated.getName() + ".", "table", updated.getId(), updated.getName(), before, after);
            if (roomChanged) {
                rooms.reconcileTableCounts(tenant, table.getBranchId(), lease);
            }
            TableStatusTrigger trigger = roomChanged ? TableStatusTrigger.TABLE_MOVED : TableStatusTrigger.TABLE_UPDATED;
            tableStatus.publishTableChanged(updated, previous, trigger);
            return TableResponse.from(updated);
        }
    }

    public BulkChange move(TableRequest.ChangeRoom request) {
        TenantContext tenant = access.context(RIGHT);
        List<String> ids = RoomTableAccess.canonicalIds(request.tableIds(), "tableIds", false);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Room destination = activeRoom(request.roomId());
            List<Table> found = ids.stream().map(access::table).toList();
            found.forEach(table -> requireSameBranch(table, destination));
            List<Table> actuallyMoving = found.stream()
                    .filter(table -> !destination.getId().equals(table.getRoomId())).toList();
            var destinationNames = tables.list(tenant, List.of(destination.getBranchId()), List.of(destination.getId())).stream()
                    .map(table -> normalizeName(table.getName())).collect(Collectors.toSet());
            for (Table table : actuallyMoving) {
                if (!destinationNames.add(normalizeName(table.getName()))) {
                    throw ApiException.badRequest("VALIDATION_ERROR", "A table with this name already exists in the destination room.");
                }
            }
            Map<String, TableStatus> previous = tableStatus.captureTableStatuses(
                    destination.getRestaurantId(), destination.getBranchId(), actuallyMoving);
            lease.checkpoint();
            BulkChange result = tables.move(destination, ids);
            if (result.modifiedCount() > 0) {
                auditLogs.record(tenant, access.branch(destination.getBranchId()), "table", "TABLES_MOVED",
                        "Chuyển " + result.modifiedCount() + " bàn sang khu vực " + destination.getName() + ".",
                        "table", null, "Nhiều bàn", Map.of(), snapshot("Số bàn đã chuyển", result.modifiedCount(), "Khu vực đích", destination.getName()));
            }
            rooms.reconcileTableCounts(tenant, destination.getBranchId(), lease);
            if (result.modifiedCount() > 0 && !actuallyMoving.isEmpty()) {
                tableStatus.publishTablesChanged(
                        destination.getRestaurantId(),
                        destination.getBranchId(),
                        actuallyMoving.stream().map(Table::getId).toList(),
                        previous,
                        TableStatusTrigger.TABLE_MOVED,
                        false
                );
            }
            return result;
        }
    }

    public TableResponse availability(TableRequest.Availability request) {
        TenantContext tenant = access.context(RIGHT);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Table table = access.table(request.tableId());
            boolean available = request.isAvailable();
            // Ban dang hien trong van co the con phien mo: giai phong thi phai dong ca phien do (BR2-22).
            boolean closesSession = available && sessions.openSession(table).isPresent();
            if (Boolean.valueOf(available).equals(table.getIsAvailable()) && !closesSession) {
                return TableResponse.from(table);
            }
            TableStatus previous = tableStatus.captureSingleTableStatus(table);
            if (available) {
                sessions.release(table, lease);
            } else {
                activeRoom(table.getRoomId());
                if (!Boolean.TRUE.equals(table.getIsActive())) {
                    throw ApiException.conflict("TABLE_INACTIVE", "The table is inactive.");
                }
                lease.checkpoint();
                sessions.reserve(table);
            }
            lease.checkpoint();
            Table updated = tables.update(table, Update.update("isAvailable", available));
            auditLogs.record(tenant, access.branch(updated.getBranchId()), "table", "TABLE_AVAILABILITY_UPDATED",
                    (available ? "Mở" : "Giữ") + " bàn " + updated.getName() + ".", "table", updated.getId(), updated.getName(),
                    snapshot("Có thể phục vụ", table.getIsAvailable()), snapshot("Có thể phục vụ", available));
            tableStatus.publishTableChanged(updated, previous, TableStatusTrigger.TABLE_AVAILABILITY_CHANGED);
            return TableResponse.from(updated);
        }
    }

    public TableResponse status(String id, boolean active) {
        TenantContext tenant = access.context(RIGHT);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Table table = access.table(id);
            if (Objects.equals(table.getIsActive(), active)) {
                return TableResponse.from(table);
            }
            TableStatus previous = tableStatus.captureSingleTableStatus(table);
            lease.checkpoint();
            Table updated = tables.update(table, Update.update("isActive", active));
            auditLogs.record(tenant, access.branch(updated.getBranchId()), "table",
                    active ? "TABLE_ACTIVATED" : "TABLE_DEACTIVATED",
                    (active ? "Kích hoạt" : "Ngừng hoạt động") + " bàn " + updated.getName() + ".",
                    "table", updated.getId(), updated.getName(), snapshot("Trạng thái", Boolean.TRUE.equals(table.getIsActive()) ? "Đang hoạt động" : "Ngừng hoạt động"),
                    snapshot("Trạng thái", active ? "Đang hoạt động" : "Ngừng hoạt động"));
            tableStatus.publishTableChanged(updated, previous,
                    active ? TableStatusTrigger.TABLE_ACTIVATED : TableStatusTrigger.TABLE_DEACTIVATED);
            return TableResponse.from(updated);
        }
    }

    public BulkChange deactivate(TableRequest.Bulk request) {
        TenantContext tenant = access.context(RIGHT);
        List<String> ids = RoomTableAccess.canonicalIds(request.tableIds(), "tableIds", true);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            List<Table> found = ids.stream().map(access::table).toList();
            var branches = found.stream().map(Table::getBranchId).distinct().toList();
            Map<String, List<Table>> activeByBranch = found.stream()
                    .filter(table -> !Boolean.FALSE.equals(table.getIsActive()))
                    .collect(Collectors.groupingBy(Table::getBranchId));
            Map<String, Map<String, TableStatus>> previousByBranch = activeByBranch.entrySet().stream()
                    .collect(Collectors.toMap(
                            Map.Entry::getKey,
                            entry -> tableStatus.captureTableStatuses(tenant.restaurantId(), entry.getKey(), entry.getValue())
                    ));
            lease.checkpoint();
            BulkChange result = tables.deactivate(tenant, branches, ids);
            if (result.modifiedCount() > 0) {
                activeByBranch.forEach((branchId, changedTables) -> auditLogs.record(tenant, access.branch(branchId), "table",
                        "TABLES_DEACTIVATED", "Ngừng hoạt động " + changedTables.size() + " bàn.", "table", null,
                        "Nhiều bàn", Map.of(), snapshot("Số bàn", changedTables.size())));
                activeByBranch.forEach((branchId, changedTables) -> tableStatus.publishTablesChanged(
                        tenant.restaurantId(),
                        branchId,
                        changedTables.stream().map(Table::getId).toList(),
                        previousByBranch.getOrDefault(branchId, Map.of()),
                        TableStatusTrigger.TABLE_DEACTIVATED,
                        true
                ));
            }
            return result;
        }
    }

    public TableResponse.Session priority(String id, TableRequest.Priority request) {
        TenantContext tenant = access.context(RIGHT);
        double priority = request.priority().doubleValue();
        if (!Double.isFinite(priority)) {
            throw ApiException.badRequest("INVALID_PRIORITY", "Priority must be a finite number.");
        }
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Table table = access.table(id);
            double oldPriority = sessions.priorities(tenant.restaurantId(), List.of(table)).getOrDefault(table.getId(), 0.0);
            TableStatus previous = tableStatus.captureSingleTableStatus(table);
            lease.checkpoint();
            TableResponse.Session updatedSession = sessions.changePriority(table, priority);
            auditLogs.record(tenant, access.branch(table.getBranchId()), "table", "TABLE_PRIORITY_UPDATED",
                    "Cập nhật thứ tự ưu tiên của bàn " + table.getName() + ".", "table", table.getId(), table.getName(),
                    snapshot("Ưu tiên", oldPriority), snapshot("Ưu tiên", priority));
            tableStatus.publishTableChanged(table, previous, TableStatusTrigger.TABLE_PRIORITY_CHANGED);
            return updatedSession;
        }
    }

    private Room activeRoom(String id) {
        Room room = access.room(id);
        if (!Boolean.TRUE.equals(room.getIsActive())) {
            throw ApiException.conflict("ROOM_INACTIVE", "The room is inactive.");
        }
        if (!Boolean.TRUE.equals(access.branch(room.getBranchId()).getIsActive())) {
            throw ApiException.conflict("BRANCH_INACTIVE", "The branch is inactive.");
        }
        return room;
    }

    private void requireUniqueName(TenantContext tenant, String branchId, String roomId, String name, String excludedId) {
        String normalizedName = normalizeName(name);
        boolean exists = tables.list(tenant, List.of(branchId), List.of(roomId)).stream()
                .anyMatch(candidate -> !candidate.getId().equals(excludedId)
                        && normalizeName(candidate.getName()).equals(normalizedName));
        if (exists) {
            throw ApiException.badRequest("VALIDATION_ERROR", "A table with this name already exists in the room.");
        }
    }

    private static String normalizeName(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    private static Map<String, Object> snapshot(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }

    private static void requireSameBranch(Table table, Room room) {
        if (!table.getBranchId().equals(room.getBranchId())) {
            throw ApiException.conflict("ROOM_BRANCH_MISMATCH", "Tables can only move within their branch.");
        }
    }
}
