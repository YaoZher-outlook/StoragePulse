package com.storagepulse.dispatch.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("dispatch_task")
public class DispatchTask {
    private Long id;
    private String taskNo;
    private Long shelfId;
    private Long stationId;
    private Long skuId;
    private Integer quantity;
    private Integer priority;
    private String status;
    private Long assignedAgvId;
    private String routeJson;
    private String traceId;
    private LocalDateTime createdAt;
    private LocalDateTime assignedAt;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private LocalDateTime updatedAt;
}
