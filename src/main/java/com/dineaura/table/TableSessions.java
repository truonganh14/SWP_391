package com.dineaura.table;

import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.ApiException;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Repository
@RequiredArgsConstructor
class TableSessions {
    private static final String SESSIONS = "guestsessions";
    private final MongoTemplate mongo;

    Map<String, Double> priorities(String restaurantId, List<Table> tables) {
        if (tables.isEmpty()) {
            return Map.of();
        }
        var branchByTable = tables.stream().collect(Collectors.toMap(Table::getId, Table::getBranchId));
        var filter = where("restaurantId").is(new ObjectId(restaurantId))
                .and("branchId").in(branchByTable.values().stream().distinct().map(ObjectId::new).toList())
                .and("tableId").in(branchByTable.keySet().stream().map(ObjectId::new).toList())
                .and("endedAt").isNull();
        var lookup = oldest(filter);
        lookup.fields().include("tableId", "branchId", "priority");
        Map<String, Double> result = new HashMap<>();
        for (Document session : mongo.find(lookup, Document.class, SESSIONS)) {
            String tableId = id(session, "tableId");
            if (id(session, "branchId").equals(branchByTable.get(tableId))) {
                result.putIfAbsent(tableId, priority(session));
            }
        }
        return result;
    }

    void reserve(Table table) {
        mongo.findAndModify(oldest(openScope(table)),
                newSession().setOnInsert("updatedAt", new Date()),
                FindAndModifyOptions.options().upsert(true), Document.class, SESSIONS);
    }

    void release(Table table, BranchMutationLock.Lease lease) {
        Document session = mongo.findOne(oldest(openScope(table)), Document.class, SESSIONS);
        if (session == null) {
            return;
        }
        ObjectId sessionId = session.getObjectId("_id");
        List<ObjectId> orders = mongo.findDistinct(query(tenantBranch(table).and("guestSessionId").is(sessionId)),
                "_id", "orders", ObjectId.class);
        if (!orders.isEmpty() && mongo.exists(query(where("orderId").in(orders).and("status").ne("cancelled")),
                "orderitems")) {
            throw ApiException.conflict("NOT_PAYMENT_YET", "The table has active order items.");
        }
        lease.checkpoint();
        mongo.updateFirst(query(openScope(table).and("_id").is(sessionId)),
                Update.update("endedAt", new Date()).currentDate("updatedAt"), SESSIONS);
    }

    TableResponse.Session changePriority(Table table, double value) {
        Document session = mongo.findAndModify(oldest(openScope(table)), newSession()
                        .set("priority", value).currentDate("updatedAt"),
                FindAndModifyOptions.options().upsert(true).returnNew(true), Document.class, SESSIONS);
        return new TableResponse.Session(id(session, "_id"), id(session, "_id"), table.getRestaurantId(),
                table.getBranchId(), table.getId(), priority(session), date(session, "endedAt"),
                date(session, "createdAt"), date(session, "updatedAt"));
    }

    private static Update newSession() {
        return new Update().setOnInsert("createdAt", new Date());
    }

    private static Criteria openScope(Table table) {
        return tenantBranch(table).and("tableId").is(new ObjectId(table.getId())).and("endedAt").isNull();
    }

    private static Criteria tenantBranch(Table table) {
        return where("restaurantId").is(new ObjectId(table.getRestaurantId()))
                .and("branchId").is(new ObjectId(table.getBranchId()));
    }

    private static Query oldest(Criteria scope) {
        return query(scope).with(Sort.by("createdAt", "_id"));
    }

    private static String id(Document document, String field) {
        return document.getObjectId(field).toHexString();
    }

    private static double priority(Document session) {
        Number value = session.get("priority", Number.class);
        return value == null ? 0 : value.doubleValue();
    }

    private static Instant date(Document session, String field) {
        Date value = session.getDate(field);
        return value == null ? null : value.toInstant();
    }
}
