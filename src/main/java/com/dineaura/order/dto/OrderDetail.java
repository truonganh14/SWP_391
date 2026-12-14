package com.dineaura.order.dto;

import com.dineaura.order.OrderItem;

import java.time.Instant;
import java.util.List;

/** Chi tiet 1 don o man "Lich su don" (BR4-20): them tien truoc thue, thue va ten cac khach da dat. */
public record OrderDetail(
        String orderId,
        String tableId,
        String tableName,
        Instant createdAt,
        Double subtotal,
        Double taxAmount,
        Double total,
        Boolean isPaid,
        String note,
        List<String> guests,
        List<OrderItem> items) {
}
