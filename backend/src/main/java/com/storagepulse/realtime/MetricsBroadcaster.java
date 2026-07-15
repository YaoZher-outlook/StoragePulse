package com.storagepulse.realtime;
import com.storagepulse.system.SystemMetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component @RequiredArgsConstructor
public class MetricsBroadcaster {
    private final RealtimeService realtime;
    private final SystemMetricsService metrics;
    @Scheduled(fixedRate = 1000) void broadcast() { realtime.metrics(metrics.snapshot()); }
}
