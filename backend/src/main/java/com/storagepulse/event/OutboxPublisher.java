package com.storagepulse.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.storagepulse.event.domain.OutboxEvent;
import com.storagepulse.event.mapper.OutboxEventMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "storagepulse.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {
    private final OutboxEventMapper mapper;
    private final KafkaTemplate<String, String> kafka;

    @Scheduled(fixedDelayString = "${storagepulse.outbox.interval-ms:250}")
    @Transactional
    public void publishBatch() {
        List<OutboxEvent> events = mapper.selectList(new LambdaQueryWrapper<OutboxEvent>()
                .eq(OutboxEvent::getStatus, "PENDING")
                .le(OutboxEvent::getNextAttemptAt, LocalDateTime.now())
                .orderByAsc(OutboxEvent::getId)
                .last("LIMIT 100"));
        for (OutboxEvent event : events) publish(event);
    }

    private void publish(OutboxEvent event) {
        try {
            kafka.send(event.getTopic(), event.getEventKey(), event.getPayloadJson()).get(3, TimeUnit.SECONDS);
            event.setStatus("PUBLISHED");
            event.setPublishedAt(LocalDateTime.now());
        } catch (Exception ex) {
            int attempts = event.getAttempts() + 1;
            event.setAttempts(attempts);
            event.setNextAttemptAt(LocalDateTime.now().plusSeconds(Math.min(60, 1L << Math.min(attempts, 5))));
            log.warn("Outbox publish failed eventId={} attempt={}: {}", event.getEventId(), attempts, ex.getMessage());
        }
        mapper.updateById(event);
    }
}
