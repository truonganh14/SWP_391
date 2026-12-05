package com.dineaura.branch;

import com.dineaura.common.ApiException;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Date;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Component
@RequiredArgsConstructor
public class BranchMutationLock {
    private static final String COLLECTION = "branch_mutation_locks";
    private static final Duration WAIT = Duration.ofSeconds(3);
    private final MongoTemplate mongo;

    public Lease acquire(String restaurantId) {
        ObjectId id = new ObjectId(restaurantId);
        ObjectId token = new ObjectId();
        long deadline = System.nanoTime() + WAIT.toNanos();
        while (true) {
            try {
                mongo.insert(new Document("_id", id).append("token", token).append("acquiredAt", new Date()),
                        COLLECTION);
                return () -> mongo.remove(query(where("_id").is(id).and("token").is(token)), COLLECTION);
            } catch (DuplicateKeyException busy) {
                if (System.nanoTime() >= deadline) {
                    throw busy();
                }
                try {
                    Thread.sleep(25);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw busy();
                }
            }
        }
    }

    // Avoid expiration while a live writer is stalled. A crashed writer leaves a lock for recovery.
    private static ApiException busy() {
        return ApiException.conflict("BRANCH_MUTATION_BUSY", "A branch change is in progress. Retry shortly.");
    }

    public interface Lease extends AutoCloseable {
        @Override
        void close();
    }
}
