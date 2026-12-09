package com.dineaura.table;

import com.dineaura.common.ApiException;
import com.dineaura.common.BulkChange;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.room.Room;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;

import java.util.Collection;
import java.util.List;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@RequiredArgsConstructor
class TableRepositoryCustomImpl implements TableRepositoryCustom {
    private final MongoTemplate mongo;

    @Override
    public List<Table> list(TenantContext tenant, Collection<String> branchIds, Collection<String> roomIds) {
        return mongo.find(query(scope(tenant.restaurantId(), branchIds).and("roomId").in(roomIds)), Table.class);
    }

    @Override
    public Table update(Table table, Update update) {
        var scope = scope(table.getRestaurantId(), List.of(table.getBranchId()))
                .and("roomId").is(table.getRoomId()).and("id").is(table.getId());
        Table result = mongo.findAndModify(query(scope), update.currentDate("updatedAt"),
                FindAndModifyOptions.options().returnNew(true), Table.class);
        if (result == null) {
            throw ApiException.notFound("TABLE_NOT_FOUND", "Table not found in the accessible scope.");
        }
        return result;
    }

    @Override
    public BulkChange move(Room destination, List<String> ids) {
        var filter = scope(destination.getRestaurantId(), List.of(destination.getBranchId()))
                .and("id").in(ids).and("roomId").ne(destination.getId());
        var result = mongo.updateMulti(query(filter), Update.update("roomId", destination.getId())
                .currentDate("updatedAt"), Table.class);
        return new BulkChange(ids.size(), result.getModifiedCount());
    }

    @Override
    public BulkChange deactivate(TenantContext tenant, List<String> branchIds, List<String> ids) {
        var filter = scope(tenant.restaurantId(), branchIds).and("id").in(ids).and("isActive").ne(false);
        var result = mongo.updateMulti(query(filter), Update.update("isActive", false)
                .currentDate("updatedAt"), Table.class);
        return new BulkChange(ids.size(), result.getModifiedCount());
    }

    private static Criteria scope(String restaurantId, Collection<String> branchIds) {
        return where("restaurantId").is(restaurantId).and("branchId").in(branchIds);
    }
}
