package com.storagepulse.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.storagepulse.dispatch.DispatchService;
import com.storagepulse.realtime.RealtimeService;
import com.storagepulse.system.SystemMetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Component
@RequiredArgsConstructor
public class EventConsumers {
    private static final String DISPATCH_GROUP = "storagepulse-dispatch-v1";
    private static final String TASK_REALTIME_GROUP = "storagepulse-task-realtime-v1";
    private final ObjectMapper objectMapper;
    private final IdempotencyService idempotency;
    private final DispatchService dispatch;
    private final RealtimeService realtime;
    private final SystemMetricsService metrics;

    @Transactional
    @KafkaListener(topics = KafkaTopics.TASK_EVENTS, groupId = DISPATCH_GROUP)
    public void dispatchEvents(String value) {
        EventEnvelope event = parse(value);
        if (!idempotency.markIfNew(DISPATCH_GROUP, event.eventId())) {
            metrics.duplicateEvent();
            return;
        }
        if (Set.of("TASK_CREATED", "TASK_REQUEUED").contains(event.eventType())) {
            dispatch.dispatch(Long.valueOf(event.aggregateId()));
        }
    }

    @Transactional
    @KafkaListener(topics = KafkaTopics.TASK_EVENTS, groupId = TASK_REALTIME_GROUP)
    public void realtimeTaskEvents(String value) {
        EventEnvelope event = parse(value);
        if (!idempotency.markIfNew(TASK_REALTIME_GROUP, event.eventId())) {
            metrics.duplicateEvent();
            return;
        }
        realtime.taskAfterCommit(event);
    }

    @KafkaListener(topics = KafkaTopics.TELEMETRY, groupId = "storagepulse-telemetry-projection-v1")
    public void telemetry(String value) {
        realtime.telemetry(parse(value));
    }

    private EventEnvelope parse(String value) {
        try { return objectMapper.readValue(value, EventEnvelope.class); }
        catch (JsonProcessingException ex) { throw new IllegalArgumentException("Invalid event envelope", ex); }
    }
}
