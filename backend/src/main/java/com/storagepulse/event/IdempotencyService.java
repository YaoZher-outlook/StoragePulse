package com.storagepulse.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.storagepulse.event.domain.ProcessedEvent;
import com.storagepulse.event.mapper.ProcessedEventMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class IdempotencyService {
    private final ProcessedEventMapper mapper;

    public boolean markIfNew(String group, String eventId) {
        if (mapper.selectCount(new LambdaQueryWrapper<ProcessedEvent>()
                .eq(ProcessedEvent::getConsumerGroup, group).eq(ProcessedEvent::getEventId, eventId)) > 0) return false;
        ProcessedEvent processed = new ProcessedEvent();
        processed.setConsumerGroup(group);
        processed.setEventId(eventId);
        processed.setProcessedAt(LocalDateTime.now());
        try {
            mapper.insert(processed);
            return true;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }
}
