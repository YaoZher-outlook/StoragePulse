package com.storagepulse.dispatch;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.dispatch.mapper.DispatchTaskMapper;
import com.storagepulse.event.OutboxService;
import com.storagepulse.realtime.AgvStatePublisher;
import com.storagepulse.warehouse.domain.Agv;
import com.storagepulse.warehouse.mapper.AgvMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TaskSimulatorTest {
    @Test
    void completionPublishesIdleTelemetryWithNoTaskAssignment() throws Exception {
        DispatchTaskMapper tasks = mock(DispatchTaskMapper.class);
        AgvMapper agvs = mock(AgvMapper.class);
        DispatchService dispatch = mock(DispatchService.class);
        OutboxService outbox = mock(OutboxService.class);
        AgvStatePublisher states = mock(AgvStatePublisher.class);

        DispatchTask task = new DispatchTask();
        task.setId(12L); task.setTaskNo("SP-12"); task.setStatus("RUNNING");
        task.setAssignedAgvId(5L); task.setTraceId("task-trace");
        task.setRouteJson("{\"points\":[{\"x\":4,\"y\":8}],\"pickupIndex\":0}");
        Agv agv = new Agv();
        agv.setId(5L); agv.setCode("AGV-05"); agv.setStatus("TO_STATION");
        agv.setGridX(4); agv.setGridY(8); agv.setBatteryLevel(70); agv.setVersion(20L);

        when(tasks.selectList(any())).thenReturn(List.of(task));
        when(tasks.selectById(12L)).thenReturn(task);
        when(agvs.selectById(5L)).thenReturn(agv);

        TaskSimulator simulator = new TaskSimulator(tasks, agvs, dispatch, new DispatchCoordinator(),
                outbox, states, new ObjectMapper());
        simulator.tick();

        assertThat(task.getStatus()).isEqualTo("COMPLETED");
        assertThat(agv.getStatus()).isEqualTo("IDLE");
        verify(states).publishAfterCommit(agv, null, true, "task-trace", "TASK_COMPLETED", "AGV_STATE_CHANGED");
        verify(dispatch).dispatchNextPending();
    }
}
