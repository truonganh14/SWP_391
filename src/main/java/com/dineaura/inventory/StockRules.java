package com.dineaura.inventory;

import com.dineaura.common.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

final class StockRules {
    // Kiểm tra điều kiện hợp lệ và ném lỗi nghiệp vụ nếu vi phạm
    static void check(boolean valid, String code) {
        if (!valid) throw ApiException.badRequest(code, "Dữ liệu kho không hợp lệ (" + code + ").");
    }

    // Kiểm tra giá trị khác null và ném lỗi không tìm thấy dữ liệu kho
    static <T> T required(T value) {
        if (value == null) throw ApiException.notFound("STOCK_NOT_FOUND", "Không tìm thấy dữ liệu kho.");
        return value;
    }

    // Kiểm tra chuỗi không rỗng và cắt khoảng trắng hai đầu
    static String name(String value) {
        check(value != null && !value.isBlank(), "INVALID_FIELDS");
        return value.strip();
    }

    // Kiểm tra danh sách dòng nguyên liệu không rỗng, không trùng và số lượng dương hợp lệ
    static void validate(List<Line> lines, String code) {
        check(lines != null && !lines.isEmpty(), code);
        Set<String> seen = new HashSet<>();
        for (Line line : lines) {
            check(line != null && line.ingredientId != null && seen.add(line.ingredientId), code);
            check(line.quantity != null && line.quantity.signum() > 0 && line.quantity.stripTrailingZeros().scale() <= 3, code);
        }
    }

    // Tính giá vốn bình quân gia quyền sau khi nhập thêm hàng vào kho
    static long average(BigDecimal current, long cost, BigDecimal added, BigDecimal totalPrice) {
        BigDecimal available = current.max(BigDecimal.ZERO);
        BigDecimal total = available.multiply(BigDecimal.valueOf(cost)).add(totalPrice);
        return total.divide(available.add(added), 0, RoundingMode.HALF_UP).longValueExact();
    }

    // Kiểm tra chênh lệch kiểm kê có vượt ngưỡng 5 phần trăm cần chủ nhà hàng duyệt không
    static boolean needsApproval(BigDecimal difference, BigDecimal book) {
        return difference.compareTo(book.abs().multiply(new BigDecimal("0.05"))) > 0;
    }
}
