package com.dineaura.model.enums;

public enum Role {
    ADMIN, OWNER, MANAGER, STAFF, KDS;

    public static Role parse(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Role.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
