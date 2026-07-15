package com.storagepulse.alert;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.storagepulse.alert.domain.Alert;
import com.storagepulse.alert.mapper.AlertMapper;
import com.storagepulse.realtime.RealtimeService;
import com.storagepulse.system.SystemMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlertService {
    private final AlertMapper mapper;
    private final StringRedisTemplate redis;
    private final RealtimeService realtime;
    private final SystemMetricsService metrics;

    public Alert createOnce(Long agvId, Long taskId, String type, String severity, String message, String traceId) {
        try {
            if (Boolean.TRUE.equals(redis.hasKey(dedupeKey(agvId, type)))) {
                metrics.deduplicatedAlert();
                return null;
            }
        } catch (RuntimeException ex) {
            log.debug("Redis alert dedupe unavailable: {}", ex.getMessage());
        }
        Alert alert = new Alert();
        alert.setAgvId(agvId);
        alert.setTaskId(taskId);
        alert.setAlertType(type);
        alert.setSeverity(severity);
        alert.setMessage(message);
        alert.setStatus("OPEN");
        alert.setTraceId(traceId);
        alert.setCreatedAt(LocalDateTime.now());
        mapper.insert(alert);
        afterCommit(() -> {
            try { redis.opsForValue().set(dedupeKey(agvId, type), traceId, Duration.ofSeconds(30)); }
            catch (RuntimeException ex) { log.debug("Redis alert dedupe write unavailable: {}", ex.getMessage()); }
        });
        realtime.alertAfterCommit(alert);
        return alert;
    }

    public void resolveAgvAlerts(Long agvId) {
        List<Alert> alerts = mapper.selectList(new LambdaQueryWrapper<Alert>()
                .eq(Alert::getAgvId, agvId).eq(Alert::getStatus, "OPEN"));
        for (Alert alert : alerts) {
            alert.setStatus("RESOLVED");
            alert.setResolvedAt(LocalDateTime.now());
            mapper.updateById(alert);
            realtime.alertAfterCommit(alert);
        }
        afterCommit(() -> {
            try { redis.delete(dedupeKey(agvId, "AGV_FAULT")); }
            catch (RuntimeException ex) { log.debug("Redis alert dedupe clear unavailable: {}", ex.getMessage()); }
        });
    }

    private String dedupeKey(Long agvId, String type) { return "sp:alert:dedupe:" + agvId + ":" + type; }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else action.run();
    }
}
