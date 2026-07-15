package com.storagepulse.dispatch;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.storagepulse.alert.AlertService;
import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.dispatch.mapper.DispatchTaskMapper;
import com.storagepulse.dispatch.mapper.TaskEventMapper;
import com.storagepulse.event.OutboxService;
import com.storagepulse.realtime.AgvStatePublisher;
import com.storagepulse.system.SystemMetricsService;
import com.storagepulse.warehouse.domain.Agv;
import com.storagepulse.warehouse.domain.Shelf;
import com.storagepulse.warehouse.domain.WarehouseStation;
import com.storagepulse.warehouse.mapper.*;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DispatchObstacleTest {
    @Test
    @SuppressWarnings("unchecked")
    void faultAndOfflineVehicleCellsAreExcludedFromNewRoutes() throws Exception {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"), DispatchTask.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"),
                com.storagepulse.dispatch.domain.TaskEvent.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"), Shelf.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"), Agv.class);

        DispatchTaskMapper tasks = mock(DispatchTaskMapper.class);
        TaskEventMapper events = mock(TaskEventMapper.class);
        AgvMapper agvs = mock(AgvMapper.class);
        ShelfMapper shelves = mock(ShelfMapper.class);
        WarehouseStationMapper stations = mock(WarehouseStationMapper.class);
        InventoryMapper inventory = mock(InventoryMapper.class);
        OutboxService outbox = mock(OutboxService.class);
        AgvStatePublisher states = mock(AgvStatePublisher.class);

        DispatchTask task = new DispatchTask();
        task.setId(21L); task.setTaskNo("SP-21"); task.setStatus("PENDING");
        task.setShelfId(1L); task.setStationId(1L); task.setQuantity(1); task.setPriority(5); task.setTraceId("trace");
        Shelf shelf = new Shelf(); shelf.setId(1L); shelf.setGridX(10); shelf.setGridY(10); shelf.setEnabled(true);
        WarehouseStation station = new WarehouseStation(); station.setId(1L); station.setGridX(15); station.setGridY(10);
        Agv fault = new Agv(); fault.setId(8L); fault.setStatus("FAULT"); fault.setGridX(5); fault.setGridY(10);
        Agv offline = new Agv(); offline.setId(9L); offline.setStatus("OFFLINE"); offline.setGridX(7); offline.setGridY(10);
        Agv idle = new Agv(); idle.setId(3L); idle.setStatus("IDLE"); idle.setEnabled(true);
        idle.setGridX(3); idle.setGridY(10); idle.setBatteryLevel(90); idle.setVersion(0L);

        when(tasks.selectById(21L)).thenReturn(task);
        when(shelves.selectById(1L)).thenReturn(shelf);
        when(stations.selectById(1L)).thenReturn(station);
        when(shelves.selectList(any())).thenReturn(List.of(shelf));
        when(agvs.selectList(any())).thenReturn(List.of(fault, offline), List.of(idle));
        when(agvs.selectById(3L)).thenReturn(idle);
        when(events.selectCount(any())).thenReturn(2L);

        ObjectMapper json = new ObjectMapper();
        DispatchService service = new DispatchService(tasks, events, agvs, shelves, stations, inventory,
                new AStarPathfinder(), new AgvSelector(), new StationDockPlanner(), new DispatchCoordinator(),
                outbox, json, mock(AlertService.class), states, new SystemMetricsService());

        DispatchTask result = service.dispatch(21L);
        RoutePlan route = json.readValue(result.getRouteJson(), RoutePlan.class);

        assertThat(result.getAssignedAgvId()).isEqualTo(3L);
        assertThat(route.points()).doesNotContain(new GridPoint(5, 10), new GridPoint(7, 10));
    }
}
