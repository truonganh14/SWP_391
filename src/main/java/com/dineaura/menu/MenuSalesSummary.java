package com.dineaura.menu;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** WF3 thống kê món từ các dòng hàng đã thanh toán do bên gọi cung cấp. */
public final class MenuSalesSummary {
    private final Map<String, Product> products = new HashMap<>();

    public record Product(String name, long quantity, double revenue) {}

    public void addPaidLine(String menuItemId, String name, int quantity, double revenue) {
        String label = Objects.requireNonNullElse(name, "Món");
        products.merge(Objects.requireNonNullElse(menuItemId, label), new Product(label, quantity, revenue),
                (previous, next) -> new Product(label, previous.quantity() + quantity, previous.revenue() + revenue));
    }

    public List<Product> topProducts() {
        return products.entrySet().stream().sorted(Map.Entry.<String, Product>comparingByValue(
                Comparator.comparingLong(Product::quantity).reversed().thenComparing(Product::name))
                .thenComparing(Map.Entry.comparingByKey()))
                .limit(10).map(Map.Entry::getValue).toList();
    }
}
