package com.storagepulse.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.storagepulse.event.EventEnvelope;
import com.storagepulse.event.KafkaTopics;
import com.storagepulse.warehouse.domain.Agv;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@Service
@RequiredArgsConstructor
public class AgvStatePublisher {
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper objectMapper;
    private final ConcurrentMap<Long, AtomicLong> sequences = new ConcurrentHashMap<>();

    public void publishAfterCommit(Agv agv, Long taskId, boolean assignmentCleared,
                                   String traceId, String reason, String eventType) {
        EventEnvelope envelope = envelope(agv, taskId, assignmentCleared, traceId, reason, eventType);
        Runnable send = () -> send(envelope);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { send.run(); }
            });
        } else send.run();
    }

    EventEnvelope envelope(Agv agv, Long taskId, boolean assignmentCleared,
                           String traceId, String reason, String eventType) {
        long persistedVersion = agv.getVersion() == null ? 0L : agv.getVersion();
        long sequence = sequences.computeIfAbsent(agv.getId(), id -> new AtomicLong(persistedVersion - 1))
                .updateAndGet(previous -> Math.max(previous + 1, persistedVersion));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("agvId", agv.getId());
        payload.put("code", agv.getCode());
        payload.put("name", agv.getName());
        payload.put("x", agv.getGridX());
        payload.put("y", agv.getGridY());
        payload.put("status", agv.getStatus());
        payload.put("batteryLevel", agv.getBatteryLevel());
        payload.put("taskId", taskId);
        payload.put("assignmentCleared", assignmentCleared);
        payload.put("reason", reason);
        return new EventEnvelope(UUID.randomUUID().toString(), traceId, eventType,
                String.valueOf(agv.getId()), sequence, Instant.now(), payload);
    }

    private void send(EventEnvelope envelope) {
        try {
            kafka.send(KafkaTopics.TELEMETRY, envelope.aggregateId(), objectMapper.writeValueAsString(envelope))
                    .whenComplete((result, error) -> {
                        if (error != null) log.warn("AGV state send failed agvId={}: {}", envelope.aggregateId(), error.getMessage());
                    });
        } catch (RuntimeException | JsonProcessingException ex) {
            log.warn("AGV state serialization/send failed agvId={}: {}", envelope.aggregateId(), ex.getMessage());
        }
    }
}
