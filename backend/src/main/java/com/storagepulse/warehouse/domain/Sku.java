package com.storagepulse.warehouse.domain;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;
@Data @TableName("sku")
public class Sku { private Long id; private String code; private String name; private String category; private String unit; private LocalDateTime createdAt; }
