package com.storagepulse.alert.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("alert")
public class Alert {
    private Long id;
    private Long agvId;
    private Long taskId;
    private String alertType;
    private String severity;
    private String message;
    private String status;
    private String traceId;
    private LocalDateTime createdAt;
    private LocalDateTime resolvedAt;
}
