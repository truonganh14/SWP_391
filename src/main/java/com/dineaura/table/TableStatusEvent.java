package com.dineaura.table;

import java.time.Instant;

/**
 * Unified realtime event payload emitted to /topic/branches/{branchId}/table-status
 * strictly after MongoDB persistence succeeds. Never carries guest tokens or credentials.
 */
public record TableStatusEvent(
        String eventId,
        TableStatusEventType eventType,
        String restaurantId,
        String branchId,
        String roomId,
        String roomName,
        boolean roomActive,
        boolean branchActive,
        String tableId,
        String tableName,
        Integer capacity,
        TableStatus tableStatus,
        TableStatus previousStatus,
        boolean isActive,
        boolean isAvailable,
        String guestSessionId,
        boolean guestSessionOpen,
        double priority,
        long version,
        long branchRevision,
        TableStatusTrigger trigger,
        Instant occurredAt
) {}
