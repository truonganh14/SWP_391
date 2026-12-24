package com.dineaura.order.dto;

import com.dineaura.order.OrderItem;

import java.util.Locale;

/**
 * Loc lich su don (BR4-20). Truong null hoac rong = khong loc theo truong do.
 * guest: khop khi ten nguoi dat mot mon chua chuoi nay, khong phan biet hoa thuong.
 */
public record HistoryFilter(String tableId, Boolean paid, String guest) {
    public static final HistoryFilter NONE = new HistoryFilter(null, null, null);

    // Kiểm tra bộ lọc lịch sử đơn có đang để trống tất cả tiêu chí hay không
    public boolean isEmpty() {
        return blank(tableId) && paid == null && blank(guest);
    }

    // Kiểm tra một đơn hàng có thỏa mãn các điều kiện lọc bàn, thanh toán và tên khách không
    public boolean matches(OrderCard order) {
        if (!blank(tableId) && !tableId.equals(order.tableId())) return false;
        if (paid != null && paid != Boolean.TRUE.equals(order.isPaid())) return false;
        if (!blank(guest)) {
            String needle = guest.trim().toLowerCase(Locale.ROOT);
            return order.items().stream().map(OrderItem::getCreatedBy)
                    .anyMatch(name -> name != null && name.toLowerCase(Locale.ROOT).contains(needle));
        }
        return true;
    }

    // Kiểm tra chuỗi có null hoặc chỉ chứa khoảng trắng hay không
    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
