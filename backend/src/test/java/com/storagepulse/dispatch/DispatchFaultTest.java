package com.storagepulse.dispatch;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.storagepulse.alert.AlertService;
import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.dispatch.mapper.DispatchTaskMapper;
import com.storagepulse.dispatch.mapper.TaskEventMapper;
import com.storagepulse.event.OutboxService;
import com.storagepulse.realtime.AgvStatePublisher;
import com.storagepulse.system.SystemMetricsService;
import com.storagepulse.warehouse.domain.Agv;
import com.storagepulse.warehouse.mapper.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.ibatis.builder.MapperBuilderAssistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import java.util.Map;

class DispatchFaultTest {
    private final DispatchTaskMapper tasks = mock(DispatchTaskMapper.class);
    private final TaskEventMapper taskEvents = mock(TaskEventMapper.class);
    private final AgvMapper agvs = mock(AgvMapper.class);
    private final ShelfMapper shelves = mock(ShelfMapper.class);
    private final WarehouseStationMapper stations = mock(WarehouseStationMapper.class);
    private final InventoryMapper inventory = mock(InventoryMapper.class);
    private final OutboxService outbox = mock(OutboxService.class);
    private final AlertService alerts = mock(AlertService.class);
    private final AgvStatePublisher agvStates = mock(AgvStatePublisher.class);
    private DispatchService service;

    @BeforeEach
    void setUp() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"), DispatchTask.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"), com.storagepulse.dispatch.domain.TaskEvent.class);
        service = new DispatchService(tasks, taskEvents, agvs, shelves, stations, inventory,
                new AStarPathfinder(), new AgvSelector(), new StationDockPlanner(), new DispatchCoordinator(),
                outbox, new ObjectMapper(), alerts, agvStates,
                new SystemMetricsService());
    }

    @Test
    void faultStopsVehicleAndRequeuesActiveTask() {
        Agv agv = new Agv(); agv.setId(3L); agv.setCode("AGV-03"); agv.setStatus("TO_STATION"); agv.setVersion(0L);
        DispatchTask task = new DispatchTask(); task.setId(9L); task.setTaskNo("SP-9"); task.setStatus("RUNNING");
        task.setAssignedAgvId(3L); task.setTraceId("trace-9");
        when(agvs.selectById(3L)).thenReturn(agv);
        when(tasks.selectOne(any())).thenReturn(task);
        when(taskEvents.selectCount(any())).thenReturn(2L);

        DispatchTask result = service.faultAgv(3L, "fault-trace");

        assertThat(agv.getStatus()).isEqualTo("FAULT");
        assertThat(result.getStatus()).isEqualTo("REQUEUED");
        assertThat(result.getAssignedAgvId()).isNull();
        verify(tasks).updateById(task);
        verify(alerts).createOnce(3L, 9L, "AGV_FAULT", "CRITICAL",
                "AGV-03 模拟故障，已触发任务改派", "fault-trace");
        verify(agvStates).publishAfterCommit(agv, null, true, "fault-trace", "AGV_FAULT", "AGV_STATE_CHANGED");
    }

    @Test
    void taskPayloadCarriesRouteAndExplicitAssignmentClearSignal() {
        DispatchTask task = new DispatchTask();
        task.setId(44L); task.setTaskNo("SP-44"); task.setStatus("REQUEUED");
        task.setShelfId(2L); task.setStationId(1L); task.setQuantity(3); task.setPriority(9);
        task.setRouteJson("{\"points\":[{\"x\":1,\"y\":2},{\"x\":2,\"y\":2}],\"pickupIndex\":1}");
        Map<String, Object> payload = service.taskPayload(task);
        assertThat(payload).containsEntry("assignmentCleared", true)
                .containsEntry("routeJson", task.getRouteJson()).containsEntry("pickupIndex", 1);
        assertThat(payload).containsKeys("assignedAgvId", "route", "quantity", "priority", "updatedAt");
    }

    @Test
    void cancelReleasesVehicleAndExplicitlyClearsItsTask() {
        Agv agv = new Agv(); agv.setId(3L); agv.setCode("AGV-03"); agv.setStatus("TO_PICK"); agv.setVersion(7L);
        DispatchTask task = new DispatchTask(); task.setId(9L); task.setTaskNo("SP-9"); task.setStatus("ASSIGNED");
        task.setAssignedAgvId(3L); task.setTraceId("trace-9");
        when(tasks.selectById(9L)).thenReturn(task);
        when(agvs.selectById(3L)).thenReturn(agv);
        when(taskEvents.selectCount(any())).thenReturn(2L);

        DispatchTask result = service.cancel(9L);

        assertThat(result.getStatus()).isEqualTo("CANCELLED");
        assertThat(agv.getStatus()).isEqualTo("IDLE");
        verify(agvStates).publishAfterCommit(agv, null, true, "trace-9", "TASK_CANCELLED", "AGV_STATE_CHANGED");
    }

    @Test
    void recoveryResolvesAlertsAndPublishesClearedIdleState() {
        Agv agv = new Agv(); agv.setId(3L); agv.setCode("AGV-03"); agv.setStatus("FAULT"); agv.setVersion(9L);
        when(agvs.selectById(3L)).thenReturn(agv);

        Agv result = service.recoverAgv(3L, "recover-trace");

        assertThat(result.getStatus()).isEqualTo("IDLE");
        verify(alerts).resolveAgvAlerts(3L);
        verify(agvStates).publishAfterCommit(agv, null, true, "recover-trace", "AGV_RECOVERED", "AGV_STATE_CHANGED");
    }
}
