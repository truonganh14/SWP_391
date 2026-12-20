package com.dineaura.inventory;

import java.util.concurrent.locks.ReentrantLock;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Serialize writes per restaurant through commit on the single backend instance. */
final class StockWriteGuard {
    private static final ReentrantLock[] locks = new ReentrantLock[128];
    static {
        for (int i = 0; i < locks.length; i++) locks[i] = new ReentrantLock();
    }

    static void lock(String restaurant) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        ReentrantLock lock = locks[Math.floorMod(restaurant.hashCode(), locks.length)];
        lock.lock();
        TransactionSynchronizationManager.registerSynchronization(new Release(lock));
    }

    private record Release(ReentrantLock lock) implements TransactionSynchronization {
        @Override
        public void afterCompletion(int status) {
            lock.unlock();
        }
    }
}
