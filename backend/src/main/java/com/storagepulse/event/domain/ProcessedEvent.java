package com.storagepulse.event.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("processed_event")
public class ProcessedEvent {
    private Long id;
    private String consumerGroup;
    private String eventId;
    private LocalDateTime processedAt;
}
