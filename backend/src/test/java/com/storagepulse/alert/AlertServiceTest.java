package com.storagepulse.alert;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.storagepulse.alert.domain.Alert;
import com.storagepulse.alert.mapper.AlertMapper;
import com.storagepulse.realtime.RealtimeService;
import com.storagepulse.system.SystemMetricsService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AlertServiceTest {
    private final AlertMapper mapper = mock(AlertMapper.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final RealtimeService realtime = mock(RealtimeService.class);
    private final SystemMetricsService metrics = new SystemMetricsService();
    private AlertService service;

    @BeforeEach
    void setUp() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"), Alert.class);
        service = new AlertService(mapper, redis, realtime, metrics);
    }

    @Test
    void repeatFaultUsesRedisDedupeMetric() {
        when(redis.hasKey("sp:alert:dedupe:3:AGV_FAULT")).thenReturn(true);
        assertThat(service.createOnce(3L, null, "AGV_FAULT", "CRITICAL", "fault", "trace")).isNull();
        assertThat(metrics.snapshot()).containsEntry("deduplicatedAlerts", 1L);
        verifyNoInteractions(mapper);
    }

    @Test
    void recoveryBroadcastsResolvedAlertsAndClearsDedupe() {
        Alert alert = new Alert(); alert.setId(8L); alert.setAgvId(3L); alert.setStatus("OPEN");
        when(mapper.selectList(any())).thenReturn(List.of(alert));
        service.resolveAgvAlerts(3L);
        assertThat(alert.getStatus()).isEqualTo("RESOLVED");
        verify(realtime).alertAfterCommit(alert);
        verify(redis).delete("sp:alert:dedupe:3:AGV_FAULT");
    }
}
