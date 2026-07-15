package com.storagepulse.warehouse.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("sys_user")
public class SysUser {
    private Long id;
    private String username;
    private String email;
    private String passwordHash;
    private String role;
    private Boolean enabled;
    private LocalDateTime emailVerifiedAt;
    private LocalDateTime createdAt;
}
