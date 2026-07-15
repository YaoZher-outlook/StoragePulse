package com.storagepulse.auth;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "storagepulse.registration")
public class RegistrationProperties {
    private boolean enabled;
    private long codeTtlSeconds = 600;
    private long resendCooldownSeconds = 60;
    private int maxVerifyAttempts = 5;
    private String codePepper;
    private String mailMode = "disabled";
}

