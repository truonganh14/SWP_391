package com.dineaura.inventory;

import java.util.Arrays;
import java.util.function.Supplier;

/**
 * Cho cac lan dat mon, duyet mon va ghi so kho cua cung chi nhanh chay lan luot (BR5-38),
 * de hai ban khong cung lay mot phan nguyen lieu. Goi long nhau trong cung luong van duoc.
 */
public final class StockLock {
    private static final Object[] LOCKS = new Object[64];

    static {
        Arrays.setAll(LOCKS, index -> new Object());
    }

    private StockLock() {}

    public static <T> T within(String branchId, Supplier<T> work) {
        synchronized (LOCKS[Math.floorMod(branchId.hashCode(), LOCKS.length)]) {
            return work.get();
        }
    }
}
