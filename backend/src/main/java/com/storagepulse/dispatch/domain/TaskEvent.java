package com.storagepulse.dispatch.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("task_event")
public class TaskEvent {
    private Long id;
    private Long taskId;
    private String eventType;
    private String detailJson;
    private String traceId;
    private LocalDateTime occurredAt;
}
