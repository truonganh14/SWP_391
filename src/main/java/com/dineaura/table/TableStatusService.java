package com.dineaura.table;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.realtime.TableStatusEventPublisher;
import com.dineaura.room.Room;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * Core service owning verified table status snapshots, GuestSession <-> Table state synchronization,
 * monotonic revision allocation, and post-commit realtime event emission.
 */
@Service
@RequiredArgsConstructor
public class TableStatusService {
    private final TableStatusAccess access;
    private final TableRepository tables;
    private final TableSessions sessions;
    private final TableStatusRevisionRepository revisions;
    private final TableStatusEventPublisher publisher;
    private final BranchMutationLock mutations;
    private final MongoTemplate mongo;

    /**
     * Explicit handoff contract for WF5 PaymentSucceeded events.
     * WF2 never queries or mutates the payments collection directly.
     */
    public record PaymentSucceededContract(
            String paymentId,
            String restaurantId,
            String branchId,
            String tableId,
            String guestSessionId,
            Instant paidAt
    ) {}

    public record GuestSessionTransitionResult(
            TableStatusSnapshotResponse.TableStatusItem tableStatus,
            boolean statusChanged
    ) {}

    public TableStatusSnapshotResponse snapshot(String branchId) {
        return snapshot(access.requireAccessibleBranch(branchId));
    }

    /** Builds a snapshot for a branch whose access was verified by the calling feature. */
    public TableStatusSnapshotResponse snapshot(Branch branch) {
        List<Room> branchRooms = findBranchRooms(branch.getRestaurantId(), branch.getId());
        Map<String, Room> roomById = branchRooms.stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        List<Table> branchTables = roomById.isEmpty()
                ? List.of()
                : findBranchTables(branch.getRestaurantId(), branch.getId(), roomById.keySet());
        List<String> tableIds = branchTables.stream().map(Table::getId).toList();
        Map<String, TableSessions.OpenSession> openByTable =
                sessions.openSessions(branch.getRestaurantId(), branch.getId(), tableIds);
        Map<String, Long> versionsByTable =
                revisions.currentTableVersions(branch.getRestaurantId(), branch.getId(), tableIds);
        long branchRevision = revisions.currentBranchRevision(branch.getRestaurantId(), branch.getId());

        boolean branchActive = Boolean.TRUE.equals(branch.getIsActive());
        List<TableStatusSnapshotResponse.TableStatusItem> items = branchTables.stream()
                .sorted(Comparator.comparing((Table t) -> roomById.get(t.getRoomId()).getName(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Table::getName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Table::getId))
                .map(table -> toItem(
                        branchActive,
                        roomById.get(table.getRoomId()),
                        table,
                        openByTable.get(table.getId()),
                        versionsByTable.getOrDefault(table.getId(), 0L)
                ))
                .toList();

        return new TableStatusSnapshotResponse(
                branch.getRestaurantId(),
                branch.getId(),
                branchActive,
                branchRevision,
                Instant.now(),
                TableStatusSnapshotResponse.Summary.from(items),
                items
        );
    }

    public TableStatusSnapshotResponse.TableStatusItem tableStatus(String branchId, String tableId) {
        Branch branch = access.requireAccessibleBranch(branchId);
        String canonicalTableId = new ObjectId(Ids.require(tableId, "tableId")).toHexString();
        Table table = mongo.findOne(query(where("id").is(canonicalTableId)
                .and("restaurantId").is(branch.getRestaurantId())
                .and("branchId").is(branch.getId())), Table.class);
        if (table == null) {
            throw ApiException.notFound("TABLE_NOT_FOUND", "Table not found in the accessible scope.");
        }
        Room room = mongo.findOne(query(where("id").is(table.getRoomId())
                .and("restaurantId").is(branch.getRestaurantId())
                .and("branchId").is(branch.getId())), Room.class);
        if (room == null) {
            throw ApiException.notFound("TABLE_NOT_FOUND", "Table not found in the accessible scope.");
        }
        TableSessions.OpenSession open = sessions.openSession(table).orElse(null);
        long version = revisions.currentTableVersions(branch.getRestaurantId(), branch.getId(), List.of(table.getId()))
                .getOrDefault(table.getId(), 0L);
        return toItem(Boolean.TRUE.equals(branch.getIsActive()), room, table, open, version);
    }

    /**
     * Opens (or reuses) a guest session and holds the table; the table becomes OCCUPIED only after an order is placed.
     */
    public GuestSessionTransitionResult openGuestSessionForTable(String restaurantId, String branchId, String tableId) {
        String canonicalRestaurant = new ObjectId(Ids.require(restaurantId, "restaurantId")).toHexString();
        String canonicalBranch = new ObjectId(Ids.require(branchId, "branchId")).toHexString();
        String canonicalTable = new ObjectId(Ids.require(tableId, "tableId")).toHexString();
        try (var lease = mutations.acquire(canonicalRestaurant)) {
            Branch branch = requirePersistedBranch(canonicalRestaurant, canonicalBranch);
            if (!Boolean.TRUE.equals(branch.getIsActive())) {
                throw ApiException.conflict("BRANCH_INACTIVE", "The branch is inactive.");
            }
            Table table = requirePersistedTable(canonicalRestaurant, canonicalBranch, canonicalTable);
            if (Boolean.TRUE.equals(table.getIsDeleted()) || !Boolean.TRUE.equals(table.getIsActive())) {
                throw ApiException.conflict("TABLE_INACTIVE", "The table is inactive.");
            }
            Room room = requirePersistedRoom(canonicalRestaurant, canonicalBranch, table.getRoomId());
            if (!Boolean.TRUE.equals(room.getIsActive())) {
                throw ApiException.conflict("ROOM_INACTIVE", "The room is inactive.");
            }

            Optional<TableSessions.OpenSession> existingBefore = sessions.openSession(table);
            TableStatus previousStatus = TableStatus.resolve(true, true, table, existingBefore.isPresent(),
                    existingBefore.map(TableSessions.OpenSession::hasOrder).orElse(null));

            lease.checkpoint();
            TableSessions.OpenResult opened = sessions.openIfAbsent(table);
            boolean availabilityUpdated = !Boolean.FALSE.equals(table.getIsAvailable());
            Table persisted = table;
            if (availabilityUpdated) {
                lease.checkpoint();
                persisted = tables.update(table, Update.update("isAvailable", false));
            }

            TableStatus currentStatus = TableStatus.resolve(true, true, persisted, true, opened.session().hasOrder());
            boolean changed = opened.created() || availabilityUpdated || previousStatus != currentStatus;
            long version;
            if (changed) {
                TableStatusEvent event = buildAndPublish(branch, room, persisted, opened.session(),
                        previousStatus, TableStatusTrigger.GUEST_SESSION_OPENED);
                version = event.version();
            } else {
                version = revisions.currentTableVersions(canonicalRestaurant, canonicalBranch, List.of(persisted.getId()))
                        .getOrDefault(persisted.getId(), 0L);
            }
            return new GuestSessionTransitionResult(
                    toItem(true, room, persisted, opened.session(), version),
                    changed
            );
        }
    }

    /**
     * WF2-16 / WF2-23 integration entry point: closes an open GuestSession (verifying no active non-cancelled
     * order items), releases Table.isAvailable=true under BranchMutationLock, and emits post-commit event.
     */
    public GuestSessionTransitionResult closeGuestSessionForTable(String restaurantId, String branchId, String tableId,
                                                                  String guestSessionId, TableStatusTrigger trigger) {
        String canonicalRestaurant = new ObjectId(Ids.require(restaurantId, "restaurantId")).toHexString();
        String canonicalBranch = new ObjectId(Ids.require(branchId, "branchId")).toHexString();
        String canonicalTable = new ObjectId(Ids.require(tableId, "tableId")).toHexString();
        String canonicalSession = guestSessionId == null || guestSessionId.isBlank()
                ? null : new ObjectId(Ids.require(guestSessionId, "guestSessionId")).toHexString();
        TableStatusTrigger effectiveTrigger = trigger == null ? TableStatusTrigger.GUEST_SESSION_CLOSED : trigger;

        try (var lease = mutations.acquire(canonicalRestaurant)) {
            Branch branch = requirePersistedBranch(canonicalRestaurant, canonicalBranch);
            Table table = requirePersistedTable(canonicalRestaurant, canonicalBranch, canonicalTable);
            Room room = requirePersistedRoom(canonicalRestaurant, canonicalBranch, table.getRoomId());
            boolean branchActive = Boolean.TRUE.equals(branch.getIsActive());
            boolean roomActive = Boolean.TRUE.equals(room.getIsActive());

            Optional<TableSessions.OpenSession> existingBefore = sessions.openSession(table);
            TableStatus previousStatus = TableStatus.resolve(branchActive, roomActive, table, existingBefore.isPresent(),
                    existingBefore.map(TableSessions.OpenSession::hasOrder).orElse(null));

            lease.checkpoint();
            boolean closed = sessions.closeOpenSession(table, canonicalSession, lease);
            boolean availabilityUpdated = !Boolean.TRUE.equals(table.getIsAvailable());
            if (!closed && !availabilityUpdated) {
                long version = revisions.currentTableVersions(canonicalRestaurant, canonicalBranch, List.of(table.getId()))
                        .getOrDefault(table.getId(), 0L);
                return new GuestSessionTransitionResult(
                        toItem(branchActive, room, table, existingBefore.orElse(null), version),
                        false
                );
            }

            Table persisted = table;
            if (availabilityUpdated) {
                lease.checkpoint();
                persisted = tables.update(table, Update.update("isAvailable", true));
            }
            TableSessions.OpenSession remaining = sessions.openSession(persisted).orElse(null);
            TableStatusEvent event = buildAndPublish(branch, room, persisted, remaining, previousStatus, effectiveTrigger);
            return new GuestSessionTransitionResult(
                    toItem(branchActive, room, persisted, remaining, event.version()),
                    true
            );
        }
    }

    /**
     * WF5 PaymentSucceeded handoff entry point. Validates the contract without reading/writing payments.
     */
    public GuestSessionTransitionResult onPaymentSucceeded(PaymentSucceededContract contract) {
        if (contract == null) {
            throw ApiException.badRequest("INVALID_PAYMENT_EVENT", "PaymentSucceeded payload is required.");
        }
        Ids.require(contract.paymentId(), "paymentId");
        return closeGuestSessionForTable(
                contract.restaurantId(),
                contract.branchId(),
                contract.tableId(),
                contract.guestSessionId(),
                TableStatusTrigger.PAYMENT_SUCCEEDED
        );
    }

    // --- Post-commit hooks for WF2-04 / WF2-05 (BranchService, RoomService, TableService) ---

    public Map<String, TableStatus> captureTableStatuses(String restaurantId, String branchId, Collection<Table> targets) {
        if (targets.isEmpty()) {
            return Map.of();
        }
        Branch branch = findBranch(restaurantId, branchId);
        if (branch == null) {
            return Map.of();
        }
        boolean branchActive = Boolean.TRUE.equals(branch.getIsActive());
        Map<String, Room> roomsById = findBranchRooms(restaurantId, branchId).stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        List<String> ids = targets.stream().map(Table::getId).toList();
        Map<String, TableSessions.OpenSession> openByTable = sessions.openSessions(restaurantId, branchId, ids);
        Map<String, TableStatus> result = new HashMap<>();
        for (Table table : targets) {
            Room room = roomsById.get(table.getRoomId());
            boolean roomActive = room != null && Boolean.TRUE.equals(room.getIsActive());
            TableSessions.OpenSession open = openByTable.get(table.getId());
            result.put(table.getId(), TableStatus.resolve(branchActive, roomActive, table, open != null,
                    open == null ? null : open.hasOrder()));
        }
        return result;
    }

    public Map<String, TableStatus> captureBranchTableStatuses(String restaurantId, String branchId) {
        Map<String, Room> roomsById = findBranchRooms(restaurantId, branchId).stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        if (roomsById.isEmpty()) {
            return Map.of();
        }
        List<Table> branchTables = findBranchTables(restaurantId, branchId, roomsById.keySet());
        return captureTableStatuses(restaurantId, branchId, branchTables);
    }

    public Map<String, TableStatus> captureRoomTableStatuses(String restaurantId, String branchId, Collection<String> roomIds) {
        if (roomIds.isEmpty()) {
            return Map.of();
        }
        List<Table> roomTables = findBranchTables(restaurantId, branchId, roomIds);
        return captureTableStatuses(restaurantId, branchId, roomTables);
    }

    public TableStatus captureSingleTableStatus(Table table) {
        return captureTableStatuses(table.getRestaurantId(), table.getBranchId(), List.of(table)).get(table.getId());
    }

    public void publishTableCreated(Table created) {
        Branch branch = findBranch(created.getRestaurantId(), created.getBranchId());
        Room room = findRoom(created.getRestaurantId(), created.getBranchId(), created.getRoomId());
        if (branch == null || room == null) {
            return;
        }
        buildAndPublish(branch, room, created, null, null, TableStatusTrigger.TABLE_CREATED);
    }

    public void publishTableChanged(Table updated, TableStatus previousStatus, TableStatusTrigger trigger) {
        Branch branch = findBranch(updated.getRestaurantId(), updated.getBranchId());
        Room room = findRoom(updated.getRestaurantId(), updated.getBranchId(), updated.getRoomId());
        if (branch == null || room == null) {
            return;
        }
        TableSessions.OpenSession open = sessions.openSession(updated).orElse(null);
        buildAndPublish(branch, room, updated, open, previousStatus, trigger);
    }

    public void publishTablesChanged(String restaurantId, String branchId, Collection<String> tableIds,
                                     Map<String, TableStatus> previousByTableId, TableStatusTrigger trigger,
                                     boolean onlyIfStatusChanged) {
        if (tableIds.isEmpty()) {
            return;
        }
        Branch branch = findBranch(restaurantId, branchId);
        if (branch == null) {
            return;
        }
        Map<String, Room> roomsById = findBranchRooms(restaurantId, branchId).stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        List<Table> found = mongo.find(query(where("restaurantId").is(restaurantId)
                .and("branchId").is(branchId)
                .and("id").in(tableIds)), Table.class);
        Map<String, TableSessions.OpenSession> openByTable = sessions.openSessions(restaurantId, branchId,
                found.stream().map(Table::getId).toList());
        boolean branchActive = Boolean.TRUE.equals(branch.getIsActive());

        for (Table table : found) {
            Room room = roomsById.get(table.getRoomId());
            if (room == null) {
                continue;
            }
            TableSessions.OpenSession open = openByTable.get(table.getId());
            TableStatus previous = previousByTableId.get(table.getId());
            TableStatus current = TableStatus.resolve(branchActive, Boolean.TRUE.equals(room.getIsActive()), table,
                    open != null, open == null ? null : open.hasOrder());
            if (onlyIfStatusChanged && previous == current) {
                continue;
            }
            buildAndPublish(branch, room, table, open, previous, trigger);
        }
    }

    public void publishRoomTablesStatusChanged(String restaurantId, String branchId, Collection<String> roomIds,
                                               Map<String, TableStatus> previousByTableId, TableStatusTrigger trigger) {
        if (roomIds.isEmpty()) {
            return;
        }
        List<String> tableIds = findBranchTables(restaurantId, branchId, roomIds).stream().map(Table::getId).toList();
        publishTablesChanged(restaurantId, branchId, tableIds, previousByTableId, trigger, true);
    }

    public void publishBranchTablesStatusChanged(String restaurantId, String branchId,
                                                 Map<String, TableStatus> previousByTableId, TableStatusTrigger trigger) {
        List<String> roomIds = findBranchRooms(restaurantId, branchId).stream().map(Room::getId).toList();
        if (roomIds.isEmpty()) {
            return;
        }
        publishRoomTablesStatusChanged(restaurantId, branchId, roomIds, previousByTableId, trigger);
    }

    private TableStatusEvent buildAndPublish(Branch branch, Room room, Table table,
                                             TableSessions.OpenSession openSession,
                                             TableStatus previousStatus, TableStatusTrigger trigger) {
        boolean branchActive = Boolean.TRUE.equals(branch.getIsActive());
        boolean roomActive = Boolean.TRUE.equals(room.getIsActive());
        boolean open = openSession != null;
        TableStatus currentStatus = TableStatus.resolve(branchActive, roomActive, table, open,
                openSession == null ? null : openSession.hasOrder());
        TableStatusEventType eventType = TableStatusEventType.resolve(previousStatus, currentStatus, trigger);
        TableStatusRevisionRepository.AllocatedRevisions allocated =
                revisions.next(branch.getRestaurantId(), branch.getId(), table.getId());

        TableStatusEvent event = new TableStatusEvent(
                UUID.randomUUID().toString(),
                eventType,
                branch.getRestaurantId(),
                branch.getId(),
                room.getId(),
                room.getName(),
                roomActive,
                branchActive,
                table.getId(),
                table.getName(),
                table.getCapacity(),
                currentStatus,
                previousStatus,
                Boolean.TRUE.equals(table.getIsActive()),
                Boolean.TRUE.equals(table.getIsAvailable()),
                open ? openSession.id() : null,
                open,
                open ? openSession.priority() : 0.0,
                allocated.tableVersion(),
                allocated.branchRevision(),
                trigger,
                Instant.now()
        );
        publisher.publish(event);
        return event;
    }

    private static TableStatusSnapshotResponse.TableStatusItem toItem(
            boolean branchActive, Room room, Table table, TableSessions.OpenSession openSession, long version) {
        boolean roomActive = room != null && Boolean.TRUE.equals(room.getIsActive());
        boolean open = openSession != null;
        TableStatus status = TableStatus.resolve(branchActive, roomActive, table, open,
                openSession == null ? null : openSession.hasOrder());
        return new TableStatusSnapshotResponse.TableStatusItem(
                table.getRestaurantId(),
                table.getBranchId(),
                table.getRoomId(),
                room == null ? null : room.getName(),
                roomActive,
                table.getId(),
                table.getName(),
                table.getCapacity(),
                status,
                Boolean.TRUE.equals(table.getIsActive()),
                Boolean.TRUE.equals(table.getIsAvailable()),
                open ? openSession.id() : null,
                open,
                open ? openSession.createdAt() : null,
                open ? openSession.priority() : 0.0,
                version,
                table.getUpdatedAt()
        );
    }

    private Branch findBranch(String restaurantId, String branchId) {
        return mongo.findOne(query(where("id").is(branchId)
                .and("restaurantId").is(restaurantId)
                .and("isDeleted").ne(true)), Branch.class);
    }

    private Branch requirePersistedBranch(String restaurantId, String branchId) {
        Branch branch = findBranch(restaurantId, branchId);
        if (branch == null) {
            throw ApiException.notFound("BRANCH_NOT_FOUND", "Branch not found in the accessible scope.");
        }
        return branch;
    }

    private Room findRoom(String restaurantId, String branchId, String roomId) {
        return mongo.findOne(query(where("id").is(roomId)
                .and("restaurantId").is(restaurantId)
                .and("branchId").is(branchId)), Room.class);
    }

    private Room requirePersistedRoom(String restaurantId, String branchId, String roomId) {
        Room room = findRoom(restaurantId, branchId, roomId);
        if (room == null) {
            throw ApiException.notFound("ROOM_NOT_FOUND", "Room not found in the accessible scope.");
        }
        return room;
    }

    private Table requirePersistedTable(String restaurantId, String branchId, String tableId) {
        Table table = mongo.findOne(query(where("id").is(tableId)
                .and("restaurantId").is(restaurantId)
                .and("branchId").is(branchId)), Table.class);
        if (table == null) {
            throw ApiException.notFound("TABLE_NOT_FOUND", "Table not found in the accessible scope.");
        }
        return table;
    }

    private List<Room> findBranchRooms(String restaurantId, String branchId) {
        return mongo.find(query(where("restaurantId").is(restaurantId).and("branchId").is(branchId)), Room.class);
    }

    private List<Table> findBranchTables(String restaurantId, String branchId, Collection<String> roomIds) {
        return mongo.find(query(where("restaurantId").is(restaurantId)
                .and("branchId").is(branchId)
                .and("roomId").in(roomIds)), Table.class);
    }
}
