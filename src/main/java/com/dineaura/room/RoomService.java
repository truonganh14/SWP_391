package com.dineaura.room;

import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.ApiException;
import com.dineaura.common.BulkChange;
import com.dineaura.common.tenant.RoomTableAccess;
import com.dineaura.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RoomService {
    private static final String RIGHT = "manage_room";
    private final RoomTableAccess access;
    private final RoomRepository rooms;
    private final BranchMutationLock mutations;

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
            Room room = new Room();
            room.setRestaurantId(branch.getRestaurantId());
            room.setBranchId(branch.getId());
            room.setName(request.name().strip());
            room.setIsSeed(false);
            lease.checkpoint();
            return RoomResponse.from(rooms.insert(room), 0);
        }
    }

    public RoomResponse rename(String id, RoomRequest.Rename request) {
        return change(id, Update.update("name", request.name().strip()));
    }

    public RoomResponse status(String id, boolean active) {
        return change(id, Update.update("isActive", active));
    }

    public BulkChange deactivate(RoomRequest.Bulk request) {
        TenantContext tenant = access.context(RIGHT);
        List<String> ids = RoomTableAccess.canonicalIds(request.roomIds(), "roomIds", true);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            List<String> branches = ids.stream().map(access::room).map(Room::getBranchId).distinct().toList();
            lease.checkpoint();
            BulkChange result = rooms.deactivate(tenant, branches, ids);
            return new BulkChange(ids.size(), result.modifiedCount());
        }
    }

    private RoomResponse change(String id, Update update) {
        TenantContext tenant = access.context(RIGHT);
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Room existing = access.room(id);
            lease.checkpoint();
            Room room = rooms.update(existing, update);
            if (room == null) {
                throw ApiException.notFound("ROOM_NOT_FOUND", "Room not found in the accessible scope.");
            }
            return responses(tenant, List.of(room.getBranchId()), List.of(room)).get(0);
        }
    }

    private List<RoomResponse> responses(TenantContext tenant, Collection<String> branches, List<Room> found) {
        var counts = rooms.tableCounts(tenant, branches, found);
        return found.stream().map(room -> RoomResponse.from(room, counts.getOrDefault(room.getId(), 0))).toList();
    }
}
