package com.dineaura.table;

public enum TableStatusEventType {
    TABLE_CREATED,
    TABLE_OCCUPIED,
    TABLE_AVAILABLE,
    TABLE_DISABLED,
    TABLE_ENABLED,
    TABLE_STATUS_CHANGED;

    public static TableStatusEventType resolve(TableStatus previousStatus, TableStatus currentStatus,
                                               TableStatusTrigger trigger) {
        if (trigger == TableStatusTrigger.TABLE_CREATED) {
            return TABLE_CREATED;
        }
        if (currentStatus == TableStatus.DISABLED && previousStatus != TableStatus.DISABLED) {
            return TABLE_DISABLED;
        }
        if (previousStatus == TableStatus.DISABLED && currentStatus != TableStatus.DISABLED) {
            if (currentStatus == TableStatus.OCCUPIED) {
                return TABLE_OCCUPIED;
            }
            return TABLE_ENABLED;
        }
        if (currentStatus == TableStatus.OCCUPIED && previousStatus != TableStatus.OCCUPIED) {
            return TABLE_OCCUPIED;
        }
        if (currentStatus == TableStatus.AVAILABLE && previousStatus != TableStatus.AVAILABLE) {
            return TABLE_AVAILABLE;
        }
        return TABLE_STATUS_CHANGED;
    }
}
