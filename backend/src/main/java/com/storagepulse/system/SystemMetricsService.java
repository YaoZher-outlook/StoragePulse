package com.storagepulse.system;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

@Service
public class SystemMetricsService {
    private final Instant startedAt = Instant.now();
    private final LongAdder intervalMessages = new LongAdder();
    private final AtomicLong totalMessages = new AtomicLong();
    private final AtomicLong messagesPerSecond = new AtomicLong();
    private final AtomicLong deduplicatedAlerts = new AtomicLong();
    private final AtomicLong duplicateEvents = new AtomicLong();
    private final AtomicLong lastDispatchMillis = new AtomicLong();
    private final AtomicInteger webSocketConnections = new AtomicInteger();

    public void message() { intervalMessages.increment(); totalMessages.incrementAndGet(); }
    public void deduplicatedAlert() { deduplicatedAlerts.incrementAndGet(); }
    public void duplicateEvent() { duplicateEvents.incrementAndGet(); }
    public void dispatchTook(long millis) { lastDispatchMillis.set(millis); }
    public void connected() { webSocketConnections.incrementAndGet(); }
    public void disconnected() { webSocketConnections.updateAndGet(value -> Math.max(0, value - 1)); }

    @Scheduled(fixedRate = 1000)
    void rollRate() { messagesPerSecond.set(intervalMessages.sumThenReset()); }

    public Map<String, Object> snapshot() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("messagesPerSecond", messagesPerSecond.get());
        result.put("totalMessages", totalMessages.get());
        result.put("webSocketConnections", webSocketConnections.get());
        result.put("deduplicatedAlerts", deduplicatedAlerts.get());
        result.put("duplicateEvents", duplicateEvents.get());
        result.put("lastDispatchMillis", lastDispatchMillis.get());
        result.put("uptimeSeconds", Duration.between(startedAt, Instant.now()).toSeconds());
        result.put("startedAt", startedAt);
        return result;
    }
}
