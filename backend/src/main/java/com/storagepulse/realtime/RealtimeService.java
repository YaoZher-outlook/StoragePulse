package com.storagepulse.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.storagepulse.event.EventEnvelope;
import com.storagepulse.system.SystemMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class RealtimeService {
    private final StringRedisTemplate redis;
    private final SimpMessagingTemplate websocket;
    private final ObjectMapper objectMapper;
    private final TelemetrySequenceGuard sequenceGuard;
    private final SystemMetricsService metrics;

    public void telemetry(EventEnvelope envelope) {
        Object rawId = envelope.payload().get("agvId");
        if (rawId == null) return;
        long agvId = Long.parseLong(rawId.toString());
        if (!sequenceGuard.accept(agvId, envelope.sequence())) {
            metrics.duplicateEvent();
            return;
        }
        try {
            String key = "sp:agv:" + agvId + ":state";
            redis.opsForValue().set(key, objectMapper.writeValueAsString(envelope), Duration.ofSeconds(15));
            redis.opsForZSet().add("sp:agv:last_seen", String.valueOf(agvId), Instant.now().toEpochMilli());
        } catch (RuntimeException | JsonProcessingException ex) {
            log.debug("Redis projection unavailable: {}", ex.getMessage());
        }
        metrics.message();
        websocket.convertAndSend("/topic/telemetry", envelope);
    }

    public void taskAfterCommit(EventEnvelope envelope) {
        afterCommit(() -> {
            metrics.message();
            websocket.convertAndSend("/topic/tasks", envelope);
        });
    }

    public void alertAfterCommit(Object alert) {
        afterCommit(() -> websocket.convertAndSend("/topic/alerts", alert));
    }

    public void metrics(Map<String, Object> value) {
        websocket.convertAndSend("/topic/metrics", value);
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else action.run();
    }
}
