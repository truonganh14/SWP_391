package com.dineaura.table;

import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * Stores strictly monotonic per-table and per-branch revision numbers using atomic MongoDB $inc,
 * without modifying the existing tables/branches collection schemas.
 */
@Repository
@RequiredArgsConstructor
public class TableStatusRevisionRepository {
    static final String COLLECTION = "table_status_revisions";
    private final MongoTemplate mongo;

    public record AllocatedRevisions(long tableVersion, long branchRevision) {}

    public AllocatedRevisions next(String restaurantId, String branchId, String tableId) {
        long tableVersion = increment(tableKey(restaurantId, branchId, tableId), restaurantId, branchId, "TABLE");
        long branchRevision = increment(branchKey(restaurantId, branchId), restaurantId, branchId, "BRANCH");
        return new AllocatedRevisions(tableVersion, branchRevision);
    }

    public long currentBranchRevision(String restaurantId, String branchId) {
        Document doc = mongo.findOne(query(where("_id").is(branchKey(restaurantId, branchId))), Document.class, COLLECTION);
        return doc == null ? 0L : revisionValue(doc);
    }

    public Map<String, Long> currentTableVersions(String restaurantId, String branchId, Collection<String> tableIds) {
        if (tableIds.isEmpty()) {
            return Map.of();
        }
        Map<String, String> keyToTable = new HashMap<>();
        for (String tableId : tableIds) {
            keyToTable.put(tableKey(restaurantId, branchId, tableId), tableId);
        }
        Map<String, Long> result = new HashMap<>();
        for (Document doc : mongo.find(query(where("_id").in(keyToTable.keySet())), Document.class, COLLECTION)) {
            String key = doc.getString("_id");
            String tableId = keyToTable.get(key);
            if (tableId != null) {
                result.put(tableId, revisionValue(doc));
            }
        }
        return result;
    }

    private long increment(String key, String restaurantId, String branchId, String scope) {
        Update update = new Update()
                .inc("revision", 1L)
                .setOnInsert("restaurantId", restaurantId)
                .setOnInsert("branchId", branchId)
                .setOnInsert("scope", scope)
                .currentDate("updatedAt");
        Document updated = mongo.findAndModify(
                query(where("_id").is(key)),
                update,
                FindAndModifyOptions.options().upsert(true).returnNew(true),
                Document.class,
                COLLECTION
        );
        return updated == null ? 1L : revisionValue(updated);
    }

    private static long revisionValue(Document doc) {
        Number value = doc.get("revision", Number.class);
        return value == null ? 0L : value.longValue();
    }

    private static String branchKey(String restaurantId, String branchId) {
        return "branch:" + restaurantId + ":" + branchId;
    }

    private static String tableKey(String restaurantId, String branchId, String tableId) {
        return "table:" + restaurantId + ":" + branchId + ":" + tableId;
    }
}
