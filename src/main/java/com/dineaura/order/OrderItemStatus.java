package com.dineaura.order;

/** Trang thai mon trong don (luu dang chuoi thuong nhu backend cu). */
public final class OrderItemStatus {
    private OrderItemStatus() {
    }

    public static final String PENDING = "pending";
    public static final String CONFIRMED = "confirmed";
    public static final String COOKING = "cooking";
    public static final String READY = "ready";
    public static final String SERVED = "served";
    public static final String CANCELLED = "cancelled";

    /** Khach chi duoc sua / xoa mon khi bep chua bat dau nau. */
    public static boolean editableByCustomer(String status) {
        return PENDING.equals(status) || CONFIRMED.equals(status);
    }
}
