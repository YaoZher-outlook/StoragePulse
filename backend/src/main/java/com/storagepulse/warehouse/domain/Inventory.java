package com.storagepulse.warehouse.domain;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;
@Data @TableName("inventory")
public class Inventory { private Long id; private Long shelfId; private Long skuId; private Integer quantity; private Integer reservedQuantity; private LocalDateTime updatedAt; }
