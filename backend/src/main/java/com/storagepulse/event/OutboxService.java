package com.storagepulse.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.storagepulse.event.domain.OutboxEvent;
import com.storagepulse.event.mapper.OutboxEventMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OutboxService {
    private final OutboxEventMapper mapper;
    private final ObjectMapper objectMapper;

    public EventEnvelope enqueue(String topic, String key, String type, String aggregateId,
                                 long sequence, String traceId, Map<String, Object> payload) {
        EventEnvelope envelope = new EventEnvelope(UUID.randomUUID().toString(), traceId, type,
                aggregateId, sequence, Instant.now(), payload == null ? Map.of() : payload);
        OutboxEvent event = new OutboxEvent();
        event.setEventId(envelope.eventId());
        event.setTopic(topic);
        event.setEventKey(key);
        event.setEventType(type);
        event.setPayloadJson(json(envelope));
        event.setStatus("PENDING");
        event.setAttempts(0);
        event.setNextAttemptAt(LocalDateTime.now());
        event.setCreatedAt(LocalDateTime.now());
        mapper.insert(event);
        return envelope;
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("event serialization failed", ex);
        }
    }
}
