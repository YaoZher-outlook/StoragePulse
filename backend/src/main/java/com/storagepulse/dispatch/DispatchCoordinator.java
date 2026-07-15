package com.storagepulse.dispatch;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

@Component
public class DispatchCoordinator {
    private final ReentrantLock lock = new ReentrantLock(true);

    public <T> T exclusive(Supplier<T> action) {
        lock.lock();
        boolean deferredUnlock = false;
        try {
            return action.get();
        } finally {
            if (lock.getHoldCount() == 1 && TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCompletion(int status) { lock.unlock(); }
                });
                deferredUnlock = true;
            }
            if (!deferredUnlock) lock.unlock();
        }
    }

    public void exclusive(Runnable action) {
        exclusive(() -> { action.run(); return null; });
    }
}
