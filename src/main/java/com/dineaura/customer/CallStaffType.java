package com.dineaura.customer;

/** Loai yeu cau khi khach goi nhan vien (UC-C04). */
public enum CallStaffType {
    WET_TISSUES("Request wet tissues"),
    REFILL_WATER("Refill water"),
    GENERAL_ASSISTANCE("General assistance");

    private final String label;

    CallStaffType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
