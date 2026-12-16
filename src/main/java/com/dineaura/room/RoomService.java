package com.dineaura.room;

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.ApiException;
import com.dineaura.common.BulkChange;
import com.dineaura.common.tenant.RoomTableAccess;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.table.TableStatus;
import com.dineaura.table.TableStatusService;
import com.dineaura.table.TableStatusTrigger;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoomService {
    private static final String RIGHT = "manage_room";
    private final RoomTableAccess access;
    private final RoomRepository rooms;
    private final BranchMutationLock mutations;
    private final TableStatusService tableStatus;
    private final AuditLogWriter auditLogs;

    public List<RoomResponse> list(String branchId) {
        TenantContext tenant = access.context(RIGHT);
        Collection<String> branches = access.branches(branchId);
        return responses(tenant, branches, rooms.list(tenant, branches));
    }

    public RoomResponse create(RoomRequest.Create request) {
        TenantContext tenant = access.context(RIGHT);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            var branch = access.createBranch(tenant, request.branchId());
            if (!Boolean.TRUE.equals(branch.getIsActive())) {
                throw ApiException.conflict("BRANCH_INACTIVE", "The branch is inactive.");
            }
            String name = request.name().strip();
            requireUniqueName(tenant, branch.getId(), name, null);
            Room room = new Room();
            room.setRestaurantId(branch.getRestaurantId());
            room.setBranchId(branch.getId());
            room.setName(name);
            room.setIsSeed(false);
            lease.checkpoint();
            Room created = rooms.insert(room);
            auditLogs.record(tenant, branch, "room", "ROOM_CREATED", "Tạo khu vực " + created.getName() + ".",
                    "room", created.getId(), created.getName(), Map.of(), snapshot("Tên khu vực", created.getName()));
            return RoomResponse.from(created, 0);
        }
    }

    public RoomResponse rename(String id, RoomRequest.Rename request) {
        return change(id, Update.update("name", request.name().strip()), request.name().strip());
    }

    public RoomResponse status(String id, boolean active) {
        TenantContext tenant = access.context(RIGHT);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Room existing = access.room(id);
            if (Objects.equals(existing.getIsActive(), active)) {
                return responses(tenant, List.of(existing.getBranchId()), List.of(existing)).get(0);
            }
            Map<String, TableStatus> previous = tableStatus.captureRoomTableStatuses(
                    tenant.restaurantId(), existing.getBranchId(), List.of(existing.getId()));
            lease.checkpoint();
            Room room = rooms.update(existing, Update.update("isActive", active));
            if (room == null) {
                throw ApiException.notFound("ROOM_NOT_FOUND", "Room not found in the accessible scope.");
            }
            auditLogs.record(tenant, access.branch(room.getBranchId()), "room",
                    active ? "ROOM_ACTIVATED" : "ROOM_DEACTIVATED",
                    (active ? "Kích hoạt" : "Ngừng hoạt động") + " khu vực " + room.getName() + ".",
                    "room", room.getId(), room.getName(), snapshot("Trạng thái", Boolean.TRUE.equals(existing.getIsActive()) ? "Đang hoạt động" : "Ngừng hoạt động"),
                    snapshot("Trạng thái", active ? "Đang hoạt động" : "Ngừng hoạt động"));
            tableStatus.publishRoomTablesStatusChanged(tenant.restaurantId(), room.getBranchId(),
                    List.of(room.getId()), previous, TableStatusTrigger.ROOM_STATUS_CHANGED);
            return responses(tenant, List.of(room.getBranchId()), List.of(room)).get(0);
        }
    }

    public BulkChange deactivate(RoomRequest.Bulk request) {
        TenantContext tenant = access.context(RIGHT);
        List<String> ids = RoomTableAccess.canonicalIds(request.roomIds(), "roomIds", true);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            List<Room> found = ids.stream().map(access::room).toList();
            List<String> branches = found.stream().map(Room::getBranchId).distinct().toList();
            Map<String, List<String>> activeRoomsByBranch = found.stream()
                    .filter(room -> !Boolean.FALSE.equals(room.getIsActive()))
                    .collect(Collectors.groupingBy(Room::getBranchId, Collectors.mapping(Room::getId, Collectors.toList())));
            Map<String, Map<String, TableStatus>> previousByBranch = activeRoomsByBranch.entrySet().stream()
                    .collect(Collectors.toMap(
                            Map.Entry::getKey,
                            entry -> tableStatus.captureRoomTableStatuses(tenant.restaurantId(), entry.getKey(), entry.getValue())
                    ));
            lease.checkpoint();
            BulkChange result = rooms.deactivate(tenant, branches, ids);
            if (result.modifiedCount() > 0) {
                activeRoomsByBranch.forEach((branchId, roomIds) -> tableStatus.publishRoomTablesStatusChanged(
                        tenant.restaurantId(),
                        branchId,
                        roomIds,
                        previousByBranch.getOrDefault(branchId, Map.of()),
                        TableStatusTrigger.ROOM_STATUS_CHANGED
                ));
                activeRoomsByBranch.forEach((branchId, roomIds) -> auditLogs.record(tenant, access.branch(branchId),
                        "room", "ROOMS_DEACTIVATED", "Ngừng hoạt động " + roomIds.size() + " khu vực.",
                        "room", null, "Nhiều khu vực", Map.of(), snapshot("Số khu vực", roomIds.size())));
            }
            return new BulkChange(ids.size(), result.modifiedCount());
        }
    }

    private RoomResponse change(String id, Update update, String renamedTo) {
        TenantContext tenant = access.context(RIGHT);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Room existing = access.room(id);
            if (!existing.getName().equals(renamedTo)) {
                requireUniqueName(tenant, existing.getBranchId(), renamedTo, existing.getId());
            }
            lease.checkpoint();
            Room room = rooms.update(existing, update);
            if (room == null) {
                throw ApiException.notFound("ROOM_NOT_FOUND", "Room not found in the accessible scope.");
            }
            if (!existing.getName().equals(room.getName())) {
                auditLogs.record(tenant, access.branch(room.getBranchId()), "room", "ROOM_RENAMED",
                        "Đổi tên khu vực " + existing.getName() + " thành " + room.getName() + ".",
                        "room", room.getId(), room.getName(), snapshot("Tên khu vực", existing.getName()),
                        snapshot("Tên khu vực", room.getName()));
            }
            return responses(tenant, List.of(room.getBranchId()), List.of(room)).get(0);
        }
    }

    private void requireUniqueName(TenantContext tenant, String branchId, String name, String excludedRoomId) {
        String normalized = normalizeName(name);
        boolean duplicate = rooms.list(tenant, List.of(branchId)).stream()
                .anyMatch(room -> !room.getId().equals(excludedRoomId)
                        && normalizeName(room.getName()).equals(normalized));
        if (duplicate) {
            throw ApiException.badRequest("VALIDATION_ERROR", "A room with this name already exists in the branch.");
        }
    }

    private static String normalizeName(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    private List<RoomResponse> responses(TenantContext tenant, Collection<String> branches, List<Room> found) {
        var counts = rooms.tableCounts(tenant, branches, found);
        return found.stream().map(room -> RoomResponse.from(room, counts.getOrDefault(room.getId(), 0))).toList();
    }

    private static Map<String, Object> snapshot(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }
}
