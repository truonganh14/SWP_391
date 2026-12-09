package com.dineaura.order.dto;

import java.time.Instant;

/** Mot mon tren man hinh bep. */
public record KitchenTicket(
        String orderItemId,
        String orderId,
        String tableName,
        String name,
        Integer quantity,
        String note,
        String status,
        Instant orderedAt) {
}
