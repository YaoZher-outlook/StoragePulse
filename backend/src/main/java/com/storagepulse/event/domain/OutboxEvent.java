package com.storagepulse.event.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("outbox_event")
public class OutboxEvent {
    private Long id;
    private String eventId;
    private String topic;
    private String eventKey;
    private String eventType;
    private String payloadJson;
    private String status;
    private Integer attempts;
    private LocalDateTime nextAttemptAt;
    private LocalDateTime createdAt;
    private LocalDateTime publishedAt;
}
