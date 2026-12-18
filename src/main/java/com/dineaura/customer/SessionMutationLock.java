package com.dineaura.customer;

import java.util.Arrays;
import java.util.function.Supplier;

/** Serializes order edits and settlement for a session in the same application instance. */
public final class SessionMutationLock {
    private static final Object[] LOCKS = new Object[128];

    static {
        Arrays.setAll(LOCKS, index -> new Object());
    }

    private SessionMutationLock() {}

    public static <T> T within(String sessionId, Supplier<T> work) {
        Object lock = LOCKS[Math.floorMod(sessionId.hashCode(), LOCKS.length)];
        synchronized (lock) {
            return work.get();
        }
    }

    /** Holds two sessions in a fixed order, so two callers cannot wait for each other. */
    public static <T> T within(String first, String second, Supplier<T> work) {
        boolean inOrder = Math.floorMod(first.hashCode(), LOCKS.length) <= Math.floorMod(second.hashCode(), LOCKS.length);
        return within(inOrder ? first : second, () -> within(inOrder ? second : first, work));
    }
}
