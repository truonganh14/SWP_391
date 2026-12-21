package com.dineaura.order;

import java.util.Map;

/**
 * Trang thai mon trong don (luu dang chuoi thuong nhu backend cu).
 *
 * Mon chi duoc di tien 1 buoc, dung thu tu:
 *   pending  --(nhan vien duyet)-->  confirmed
 *   confirmed --(bep bat dau nau)--> cooking
 *   cooking  --(bep nau xong)-->     ready
 *   ready    --(nhan vien mang ra)--> served
 * Mon chua nau (pending/confirmed) co the bi huy -> cancelled.
 */
public final class OrderItemStatus {
    // Chi chua hang so trang thai mon, khong tao doi tuong
    private OrderItemStatus() {
    }

    public static final String PENDING = "pending";
    public static final String CONFIRMED = "confirmed";
    public static final String COOKING = "cooking";
    public static final String READY = "ready";
    public static final String SERVED = "served";
    public static final String CANCELLED = "cancelled";

    /** Buoc tiep theo cua tung trang thai. */
    private static final Map<String, String> NEXT = Map.of(
            PENDING, CONFIRMED,
            CONFIRMED, COOKING,
            COOKING, READY,
            READY, SERVED);

    /** Chi cho phep chuyen sang dung buoc ke tiep (khong nhay coc, khong quay lui). */
    public static boolean canMove(String from, String to) {
        return to != null && to.equals(NEXT.get(from));
    }

    /** Mon chua nau: khach/nhan vien con duoc sua so luong, ghi chu hoac huy. */
    public static boolean editable(String status) {
        return PENDING.equals(status) || CONFIRMED.equals(status);
    }
}
