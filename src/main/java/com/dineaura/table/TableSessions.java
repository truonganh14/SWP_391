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
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Repository
@RequiredArgsConstructor
class TableSessions {
    private static final String SESSIONS = "guestsessions";
    private final MongoTemplate mongo;

    record OpenSession(String id, String tableId, String branchId, double priority, Instant createdAt, Boolean hasOrder) {
        OpenSession(String id, String tableId, String branchId, double priority, Instant createdAt) {
            this(id, tableId, branchId, priority, createdAt, null);
        }
    }

    record OpenResult(OpenSession session, boolean created) {}

    Map<String, OpenSession> openSessions(String restaurantId, String branchId, Collection<String> tableIds) {
        if (tableIds.isEmpty()) {
            return Map.of();
        }
        var filter = where("restaurantId").is(new ObjectId(restaurantId))
                .and("branchId").is(new ObjectId(branchId))
                .and("tableId").in(tableIds.stream().map(ObjectId::new).toList())
                .and("endedAt").isNull();
        var lookup = oldest(filter);
        lookup.fields().include("_id", "tableId", "branchId", "priority", "createdAt", "hasOrder");
        Map<String, OpenSession> result = new HashMap<>();
        for (Document session : mongo.find(lookup, Document.class, SESSIONS)) {
            String tableId = id(session, "tableId");
            if (branchId.equals(id(session, "branchId"))) {
                result.putIfAbsent(tableId, toOpenSession(session));
            }
        }
        return result;
    }

    Optional<OpenSession> openSession(Table table) {
        var lookup = oldest(openScope(table));
        lookup.fields().include("_id", "tableId", "branchId", "priority", "createdAt", "hasOrder");
        Document session = mongo.findOne(lookup, Document.class, SESSIONS);
        return session == null ? Optional.empty() : Optional.of(toOpenSession(session));
    }

    OpenResult openIfAbsent(Table table) {
        Optional<OpenSession> existing = openSession(table);
        if (existing.isPresent()) {
            return new OpenResult(existing.get(), false);
        }
        Document inserted = mongo.findAndModify(oldest(openScope(table)),
                newSession().setOnInsert("updatedAt", new Date()),
                FindAndModifyOptions.options().upsert(true).returnNew(true), Document.class, SESSIONS);
        return new OpenResult(toOpenSession(inserted), true);
    }

    boolean closeOpenSession(Table table, String expectedSessionId, BranchMutationLock.Lease lease) {
        Criteria scope = openScope(table);
        if (expectedSessionId != null && !expectedSessionId.isBlank()) {
            scope = scope.and("_id").is(new ObjectId(expectedSessionId));
        }
        Document session = mongo.findOne(oldest(scope), Document.class, SESSIONS);
        if (session == null) {
            return false;
        }
        ObjectId sessionId = session.getObjectId("_id");
        List<ObjectId> orders = mongo.findDistinct(query(tenantBranch(table).and("guestSessionId").is(sessionId)),
                "_id", "orders", ObjectId.class);
        if (!orders.isEmpty() && mongo.exists(query(where("orderId").in(orders).and("status").ne("cancelled")),
                "orderitems")) {
            throw ApiException.conflict("NOT_PAYMENT_YET", "The table has active order items.");
        }
        lease.checkpoint();
        var result = mongo.updateFirst(query(openScope(table).and("_id").is(sessionId)),
                Update.update("endedAt", new Date()).currentDate("updatedAt"), SESSIONS);
        return result.getModifiedCount() > 0;
    }

    private static OpenSession toOpenSession(Document session) {
        return new OpenSession(
                id(session, "_id"),
                id(session, "tableId"),
                id(session, "branchId"),
                priority(session),
                date(session, "createdAt"),
                session.getBoolean("hasOrder")
        );
    }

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
        Document session = mongo.findOne(oldest(openScope(table)), Document.class, SESSIONS);
        if (session != null) {
            if (session.get("hasOrder") == null) {
                mongo.updateFirst(query(openScope(table).and("_id").is(session.getObjectId("_id")).and("hasOrder").is(null)),
                        Update.update("hasOrder", false).currentDate("updatedAt"), SESSIONS);
            }
            return;
        }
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
        return new Update().setOnInsert("createdAt", new Date()).setOnInsert("hasOrder", false);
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
