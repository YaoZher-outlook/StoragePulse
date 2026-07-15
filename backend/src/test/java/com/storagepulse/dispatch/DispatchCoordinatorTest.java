package com.storagepulse.dispatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

class DispatchCoordinatorTest {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @AfterEach void cleanUp() {
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.clearSynchronization();
        executor.shutdownNow();
    }

    @Test
    void holdsCoordinatorLockUntilTransactionCompletion() throws Exception {
        DispatchCoordinator coordinator = new DispatchCoordinator();
        TransactionSynchronizationManager.initSynchronization();
        coordinator.exclusive(() -> "first");
        List<TransactionSynchronization> callbacks = TransactionSynchronizationManager.getSynchronizations();

        Future<String> waiting = executor.submit(() -> coordinator.exclusive(() -> "second"));
        Thread.sleep(80);
        assertThat(waiting.isDone()).isFalse();

        callbacks.forEach(callback -> callback.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        TransactionSynchronizationManager.clearSynchronization();
        assertThat(waiting.get(1, TimeUnit.SECONDS)).isEqualTo("second");
    }
}
