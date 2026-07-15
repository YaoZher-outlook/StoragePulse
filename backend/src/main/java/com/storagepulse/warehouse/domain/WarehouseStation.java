package com.storagepulse.warehouse.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("warehouse_station")
public class WarehouseStation {
    private Long id;
    private String code;
    private String name;
    private String stationType;
    private Integer gridX;
    private Integer gridY;
    private LocalDateTime createdAt;
}
