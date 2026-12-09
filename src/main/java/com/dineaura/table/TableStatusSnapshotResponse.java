package com.dineaura.table;

import java.time.Instant;
import java.util.List;

public record TableStatusSnapshotResponse(
        String restaurantId,
        String branchId,
        boolean branchActive,
        long branchRevision,
        Instant snapshotAt,
        Summary summary,
        List<TableStatusItem> tables
) {
    public record Summary(int totalTables, int available, int occupied, int unavailable, int disabled) {
        public static Summary from(List<TableStatusItem> items) {
            int available = 0;
            int occupied = 0;
            int unavailable = 0;
            int disabled = 0;
            for (TableStatusItem item : items) {
                switch (item.tableStatus()) {
                    case AVAILABLE -> available++;
                    case OCCUPIED -> occupied++;
                    case UNAVAILABLE -> unavailable++;
                    case DISABLED -> disabled++;
                }
            }
            return new Summary(items.size(), available, occupied, unavailable, disabled);
        }
    }

    public record TableStatusItem(
            String restaurantId,
            String branchId,
            String roomId,
            String roomName,
            boolean roomActive,
            String tableId,
            String tableName,
            Integer capacity,
            TableStatus tableStatus,
            boolean isActive,
            boolean isAvailable,
            String guestSessionId,
            boolean guestSessionOpen,
            Instant guestSessionOpenedAt,
            double priority,
            long version,
            Instant updatedAt
    ) {}
}
