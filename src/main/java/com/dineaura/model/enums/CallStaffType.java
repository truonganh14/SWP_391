package com.dineaura.model.enums;

/** Loai yeu cau khi khach goi nhan vien (UC-C04). */
public enum CallStaffType {
    WET_TISSUES("Request wet tissues"),
    REFILL_WATER("Refill water"),
    GENERAL_ASSISTANCE("General assistance"),
    /** Khach chon thanh toan tien mat o man thanh toan. */
    CASH_PAYMENT("Cash payment request");

    private final String label;

    CallStaffType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
