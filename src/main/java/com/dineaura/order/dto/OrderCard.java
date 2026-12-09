package com.dineaura.order.dto;

import com.dineaura.order.OrderItem;

import java.time.Instant;
import java.util.List;

/** Mot don hien tren man nhan vien / lich su: thong tin don + ten ban + cac mon. */
public record OrderCard(
        String orderId,
        String tableId,
        String tableName,
        Instant createdAt,
        Double total,
        Boolean isPaid,
        String note,
        List<OrderItem> items) {
}
