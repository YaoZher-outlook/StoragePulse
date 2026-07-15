package com.storagepulse.warehouse.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("shelf")
public class Shelf {
    private Long id;
    private String code;
    private String name;
    private String zoneCode;
    private Integer gridX;
    private Integer gridY;
    private Integer capacity;
    private Boolean enabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
