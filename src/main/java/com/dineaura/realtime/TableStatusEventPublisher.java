package com.dineaura.realtime;

import com.dineaura.table.TableStatusEvent;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;

/**
 * Publishes committed TableStatusEvent payloads to /topic/branches/{branchId}/table-status.
 *
 * <p>Delivery runs strictly after MongoDB persistence succeeds. If the broker throws,
 * the committed write is preserved and bounded asynchronous retries are scheduled while
 * clients remain able to reconcile from GET /api/branches/{branchId}/table-status.</p>
 */
@Slf4j
@Component
public class TableStatusEventPublisher {
    public static final String TOPIC_PREFIX = "/topic/branches/";
    public static final String TOPIC_SUFFIX = "/table-status";
    private static final int MAX_ATTEMPTS = 3;
    private static final long BASE_BACKOFF_MS = 150L;

    private final BiConsumer<String, TableStatusEvent> sender;
    private final ScheduledExecutorService retryExecutor;
    private final long backoffMs;
    private final AtomicLong publishedCount = new AtomicLong();
    private final AtomicLong failedDeliveries = new AtomicLong();

    @Autowired
    public TableStatusEventPublisher(SimpMessagingTemplate messagingTemplate) {
        this(messagingTemplate::convertAndSend, defaultExecutor(), BASE_BACKOFF_MS);
    }

    TableStatusEventPublisher(BiConsumer<String, TableStatusEvent> sender,
                              ScheduledExecutorService retryExecutor,
                              long backoffMs) {
        this.sender = sender;
        this.retryExecutor = retryExecutor;
        this.backoffMs = backoffMs;
    }

    public static String branchTopic(String branchId) {
        return TOPIC_PREFIX + branchId + TOPIC_SUFFIX;
    }

    public void publish(TableStatusEvent event) {
        if (event == null || event.branchId() == null) {
            return;
        }
        deliver(branchTopic(event.branchId()), event, 1);
    }

    private void deliver(String destination, TableStatusEvent event, int attempt) {
        try {
            sender.accept(destination, event);
            publishedCount.incrementAndGet();
        } catch (RuntimeException failure) {
            if (attempt < MAX_ATTEMPTS && !retryExecutor.isShutdown()) {
                long delay = backoffMs * attempt;
                log.warn("TableStatusEvent delivery failed (attempt {}/{}) eventId={} branchId={} tableId={} version={}; retrying in {}ms",
                        attempt, MAX_ATTEMPTS, event.eventId(), event.branchId(), event.tableId(), event.version(), delay, failure);
                retryExecutor.schedule(() -> deliver(destination, event, attempt + 1), delay, TimeUnit.MILLISECONDS);
            } else {
                failedDeliveries.incrementAndGet();
                log.error("TableStatusEvent delivery exhausted after {} attempts eventId={} branchId={} tableId={} version={}; clients must reconcile via Snapshot API",
                        attempt, event.eventId(), event.branchId(), event.tableId(), event.version(), failure);
            }
        }
    }

    public long publishedCount() {
        return publishedCount.get();
    }

    public long failedDeliveries() {
        return failedDeliveries.get();
    }

    @PreDestroy
    void shutdown() {
        retryExecutor.shutdownNow();
    }

    private static ScheduledExecutorService defaultExecutor() {
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, task -> {
            Thread thread = new Thread(task, "table-status-event-retry");
            thread.setDaemon(true);
            return thread;
        });
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }
}
