package com.dineaura.room;

import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.BulkChange;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.table.Table;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.mongodb.client.model.Aggregates.group;
import static com.mongodb.client.model.Aggregates.match;
import static com.mongodb.client.model.Accumulators.sum;
import static com.mongodb.client.model.Filters.and;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.in;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Repository
@RequiredArgsConstructor
public class RoomRepository {
    private final MongoTemplate mongo;

    public List<Room> list(TenantContext tenant, Collection<String> branchIds) {
        return mongo.find(query(scope(tenant.restaurantId(), branchIds)), Room.class);
    }

    public List<Room> findByIdsInBranch(String restaurantId, String branchId, Collection<String> roomIds) {
        if (roomIds.isEmpty()) {
            return List.of();
        }
        var converter = mongo.getConverter();
        var ids = roomIds.stream().map(id -> converter.convertId(id, ObjectId.class)).toList();
        // Read both BSON types for legacy references without rewriting the rooms.
        var filter = and(in("restaurantId", referenceValues(restaurantId)),
                in("branchId", referenceValues(branchId)), in("_id", ids));
        return mongo.getCollection(mongo.getCollectionName(Room.class)).find(filter)
                .map(document -> converter.read(Room.class, document)).into(new ArrayList<>());
    }

    private static List<Object> referenceValues(String id) {
        return ObjectId.isValid(id) ? List.of(new ObjectId(id), id) : List.of(id);
    }

    Room insert(Room room) {
        return mongo.insert(room);
    }

    Room update(Room room, Update update) {
        return mongo.findAndModify(query(scope(room.getRestaurantId(), List.of(room.getBranchId()))
                        .and("id").is(room.getId())), update.currentDate("updatedAt"),
                FindAndModifyOptions.options().returnNew(true), Room.class);
    }

    BulkChange deactivate(TenantContext tenant, List<String> branchIds, List<String> ids) {
        return BulkChange.from(mongo.updateMulti(query(scope(tenant.restaurantId(), branchIds)
                        .and("id").in(ids).and("isActive").ne(false)),
                Update.update("isActive", false).currentDate("updatedAt"), Room.class));
    }

    Map<String, Integer> tableCounts(TenantContext tenant, Collection<String> branchIds, List<Room> rooms) {
        if (rooms.isEmpty()) {
            return Map.of();
        }
        Map<String, String> roomBranches = new HashMap<>();
        rooms.forEach(room -> roomBranches.put(room.getId(), room.getBranchId()));
        var filter = and(eq("restaurantId", new ObjectId(tenant.restaurantId())),
                in("branchId", branchIds.stream().map(ObjectId::new).toList()),
                in("roomId", roomBranches.keySet().stream().map(ObjectId::new).toList()));
        Map<String, Integer> counts = new HashMap<>();
        mongo.getCollection(mongo.getCollectionName(Table.class))
                .aggregate(List.of(match(filter), group(new Document("roomId", "$roomId")
                        .append("branchId", "$branchId"), sum("count", 1))))
                .forEach(row -> {
                    Document key = row.get("_id", Document.class);
                    String roomId = key.getObjectId("roomId").toHexString();
                    if (key.getObjectId("branchId").toHexString().equals(roomBranches.get(roomId))) {
                        counts.put(roomId, row.get("count", Number.class).intValue());
                    }
                });
        return counts;
    }

    public void reconcileTableCounts(TenantContext tenant, String branchId, BranchMutationLock.Lease lease) {
        List<String> branches = List.of(branchId);
        List<Room> rooms = list(tenant, branches);
        Map<String, Integer> counts = tableCounts(tenant, branches, rooms);
        for (Room room : rooms) {
            int count = counts.getOrDefault(room.getId(), 0);
            if (!Integer.valueOf(count).equals(room.getNumberOfTable())) {
                lease.checkpoint();
                mongo.updateFirst(query(scope(room.getRestaurantId(), branches).and("id").is(room.getId())),
                        Update.update("numberOfTable", count).currentDate("updatedAt"), Room.class);
            }
        }
    }

    private static Criteria scope(String restaurantId, Collection<String> branchIds) {
        return where("restaurantId").is(restaurantId).and("branchId").in(branchIds);
    }
}
