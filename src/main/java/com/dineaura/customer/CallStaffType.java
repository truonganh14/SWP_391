package com.dineaura.customer;

/** Loai yeu cau khi khach goi nhan vien (UC-C04). */
public enum CallStaffType {
    WET_TISSUES("Cần khăn ướt"),
    REFILL_WATER("Cần thêm nước"),
    GENERAL_ASSISTANCE("Cần hỗ trợ"),
    /** Khach chon thanh toan tien mat o man thanh toan. */
    CASH_PAYMENT("Muốn trả tiền mặt");

    private final String label;

    CallStaffType(String label) {
        this.label = label;
    }

    // Ten tieng Viet cua loai goi nhan vien (khan uot, them nuoc, ho tro, tra tien mat)
    public String label() {
        return label;
    }
}
