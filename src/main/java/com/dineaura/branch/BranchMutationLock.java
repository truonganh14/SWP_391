package com.dineaura.branch;

import com.dineaura.common.ApiException;
import com.mongodb.MongoException;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.AggregationUpdate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Component
@Slf4j
public class BranchMutationLock {
    static final String COLLECTION = "branch_mutation_locks";
    private static final Duration WAIT = Duration.ofSeconds(3);
    private static final Duration LEGACY_GRACE = Duration.ofMinutes(5);
    private final MongoTemplate mongo;
    private final Duration duration;
    private final Duration renewalInterval;
    private final ScheduledThreadPoolExecutor renewals = new ScheduledThreadPoolExecutor(2, task -> {
        Thread thread = new Thread(task, "branch-mutation-lease");
        thread.setDaemon(true);
        return thread;
    });

    @Autowired
    public BranchMutationLock(MongoTemplate mongo) {
        this(mongo, Duration.ofSeconds(60), Duration.ofSeconds(10));
    }

    BranchMutationLock(MongoTemplate mongo, Duration duration, Duration renewalInterval) {
        this.mongo = mongo;
        this.duration = duration;
        this.renewalInterval = renewalInterval;
        renewals.setRemoveOnCancelPolicy(true);
    }

    public Lease acquire(String restaurantId) {
        ObjectId id = new ObjectId(restaurantId);
        ObjectId token = new ObjectId();
        long deadline = System.nanoTime() + WAIT.toNanos();
        var claim = claimUpdate(token);
        while (true) {
            try {
                Document owner = mongo.findAndModify(query(where("_id").is(id)), claim,
                        FindAndModifyOptions.options().upsert(true).returnNew(true), Document.class, COLLECTION);
                if (owner != null && token.equals(owner.get("token"))) {
                    return new HeldLease(id, token);
                }
            } catch (DuplicateKeyException collision) {
                // Another instance can insert the same _id during the first upsert.
            }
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

    private AggregationUpdate claimUpdate(ObjectId token) {
        var noOwner = new Document("$eq", List.of(new Document("$type", "$token"), "missing"));
        var expired = new Document("$and", List.of(
                new Document("$eq", List.of(new Document("$type", "$expiresAt"), "date")),
                new Document("$lte", List.of("$expiresAt", "$$NOW"))));
        var legacyExpired = new Document("$and", List.of(
                new Document("$eq", List.of(new Document("$type", "$expiresAt"), "missing")),
                new Document("$eq", List.of(new Document("$type", "$acquiredAt"), "date")),
                new Document("$lte", List.of("$acquiredAt",
                        new Document("$subtract", List.of("$$NOW", LEGACY_GRACE.toMillis()))))));
        var available = new Document("$or", List.of(noOwner, expired, legacyExpired));
        var claimed = new Document("_id", "$_id").append("token", token)
                .append("acquiredAt", "$$NOW").append("expiresAt", renewedExpiry());
        return AggregationUpdate.from(List.of(context -> new Document("$replaceWith",
                new Document("$cond", List.of(available, claimed, "$$ROOT")))));
    }

    private Document renewedExpiry() {
        return new Document("$add", List.of("$$NOW", duration.toMillis()));
    }

    @PreDestroy
    void stopRenewals() {
        renewals.shutdownNow();
    }

    private static ApiException busy() {
        return ApiException.conflict("BRANCH_MUTATION_BUSY", "A branch change is in progress. Retry shortly.");
    }

    public interface Lease extends AutoCloseable {
        void checkpoint();

        @Override
        void close();
    }

    private final class HeldLease implements Lease {
        private final ObjectId id;
        private final ObjectId token;
        private final ScheduledFuture<?> heartbeat;
        private volatile boolean lost;

        private HeldLease(ObjectId id, ObjectId token) {
            this.id = id;
            this.token = token;
            long interval = renewalInterval.toMillis();
            heartbeat = renewals.scheduleWithFixedDelay(this::renewInBackground, interval, interval, TimeUnit.MILLISECONDS);
        }

        private Query owned() {
            return query(where("_id").is(id).and("token").is(token));
        }

        private boolean renew() {
            if (lost) {
                return false;
            }
            var current = owned().addCriteria(Criteria.expr(() -> new Document("$gt", List.of("$expiresAt", "$$NOW"))));
            var update = AggregationUpdate.from(List.of(context -> new Document("$set",
                    new Document("expiresAt", renewedExpiry()))));
            if (mongo.updateFirst(current, update, COLLECTION).getMatchedCount() == 0) {
                lost = true;
                heartbeat.cancel(false);
                return false;
            }
            return true;
        }

        private void renewInBackground() {
            try {
                renew();
            } catch (DataAccessException | MongoException failure) {
                log.warn("Could not renew branch mutation lease: {}", failure.getClass().getSimpleName());
            }
        }

        @Override
        public void checkpoint() {
            if (!renew()) {
                throw busy();
            }
        }

        @Override
        public void close() {
            heartbeat.cancel(false);
            try {
                mongo.remove(owned(), COLLECTION);
            } catch (DataAccessException | MongoException failure) {
                log.warn("Could not release branch mutation lease: {}", failure.getClass().getSimpleName());
            }
        }
    }
}
