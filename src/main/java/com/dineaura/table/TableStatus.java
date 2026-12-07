package com.dineaura.table;

/**
 * Verified operational status of a table derived strictly from persisted domain state:
 * Branch.isActive, Room.isActive, Table.isActive/isDeleted/isAvailable, and open GuestSession.
 *
 * <p>Does not fabricate RESERVED or ORDER/PAYMENT states that are not modeled or owned by WF2.</p>
 */
public enum TableStatus {
    AVAILABLE,
    OCCUPIED,
    UNAVAILABLE,
    DISABLED;

    public static TableStatus resolve(boolean branchActive, boolean roomActive, Table table, boolean openGuestSession) {
        if (table == null
                || Boolean.TRUE.equals(table.getIsDeleted())
                || !Boolean.TRUE.equals(table.getIsActive())
                || !roomActive
                || !branchActive) {
            return DISABLED;
        }
        if (openGuestSession) {
            return OCCUPIED;
        }
        if (!Boolean.TRUE.equals(table.getIsAvailable())) {
            return UNAVAILABLE;
        }
        return AVAILABLE;
    }
}
