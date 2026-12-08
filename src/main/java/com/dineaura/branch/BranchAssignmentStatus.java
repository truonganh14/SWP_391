package com.dineaura.branch;

public enum BranchAssignmentStatus {
    ACTIVE,
    REMOVED;

    public static BranchAssignmentStatus parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return BranchAssignmentStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
