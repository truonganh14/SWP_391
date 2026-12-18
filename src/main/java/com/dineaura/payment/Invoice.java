package com.dineaura.payment;

import java.util.List;

/** Snapshot lưu cùng giao dịch đã thanh toán để in lại và tổng hợp doanh thu. */
public record Invoice(String tableId, String tableName, List<String> orderIds,
                      List<Line> lines, double subtotal, double tax, long total, boolean payable) {
    public record Line(String orderItemId, String menuItemId, String name,
                       int quantity, double subtotal, double tax, double total) {}

    /** Cung mon, tien va trang thai; ban co the khac vi phien da chuyen ban (BR3-36). */
    boolean sameBill(Invoice other) {
        return equals(new Invoice(tableId, tableName, other.orderIds(), other.lines(), other.subtotal(),
                other.tax(), other.total(), other.payable()));
    }
}
