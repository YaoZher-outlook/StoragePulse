package com.storagepulse.warehouse.domain;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;
@Data @TableName("agv")
public class Agv { private Long id; private String code; private String name; private String status; private Integer gridX; private Integer gridY; private Integer batteryLevel; private Boolean enabled; private Long version; private LocalDateTime createdAt; private LocalDateTime updatedAt; }
