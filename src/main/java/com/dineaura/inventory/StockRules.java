package com.dineaura.inventory;

import com.dineaura.common.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

final class StockRules {
    static void check(boolean valid, String code) {
        if (!valid) throw ApiException.badRequest(code, "Dữ liệu kho không hợp lệ (" + code + ").");
    }

    static <T> T required(T value) {
        if (value == null) throw ApiException.notFound("STOCK_NOT_FOUND", "Không tìm thấy dữ liệu kho.");
        return value;
    }

    static String name(String value) {
        check(value != null && !value.isBlank(), "INVALID_FIELDS");
        return value.strip();
    }

    static void validate(List<Line> lines, String code) {
        check(lines != null && !lines.isEmpty(), code);
        Set<String> seen = new HashSet<>();
        for (Line line : lines) {
            check(line != null && line.ingredientId != null && seen.add(line.ingredientId), code);
            check(line.quantity != null && line.quantity.signum() > 0 && line.quantity.stripTrailingZeros().scale() <= 3, code);
        }
    }

    static long average(BigDecimal current, long cost, BigDecimal added, BigDecimal totalPrice) {
        BigDecimal available = current.max(BigDecimal.ZERO);
        BigDecimal total = available.multiply(BigDecimal.valueOf(cost)).add(totalPrice);
        return total.divide(available.add(added), 0, RoundingMode.HALF_UP).longValueExact();
    }

    static boolean needsApproval(BigDecimal difference, BigDecimal book) {
        return difference.compareTo(book.abs().multiply(new BigDecimal("0.05"))) > 0;
    }
}
