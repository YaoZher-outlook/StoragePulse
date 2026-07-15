package com.storagepulse.event;

import java.time.Instant;
import java.util.Map;

public record EventEnvelope(
        String eventId,
        String traceId,
        String eventType,
        String aggregateId,
        long sequence,
        Instant occurredAt,
        Map<String, Object> payload) {
}
