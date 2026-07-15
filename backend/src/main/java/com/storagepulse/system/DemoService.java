package com.storagepulse.system;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.storagepulse.dispatch.DispatchService;
import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.dispatch.mapper.DispatchTaskMapper;
import com.storagepulse.shared.BusinessException;
import com.storagepulse.warehouse.domain.Agv;
import com.storagepulse.warehouse.domain.Inventory;
import com.storagepulse.warehouse.domain.WarehouseStation;
import com.storagepulse.warehouse.mapper.AgvMapper;
import com.storagepulse.warehouse.mapper.InventoryMapper;
import com.storagepulse.warehouse.mapper.WarehouseStationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DemoService {
    private final DispatchService dispatch;
    private final DispatchTaskMapper tasks;
    private final InventoryMapper inventory;
    private final WarehouseStationMapper stations;
    private final AgvMapper agvs;

    public List<DispatchTask> orderBurst(int count, String traceId) {
        List<Inventory> stock = inventory.selectList(new LambdaQueryWrapper<Inventory>()
                .gt(Inventory::getQuantity, 10).orderByDesc(Inventory::getQuantity));
        WarehouseStation station = stations.selectOne(new LambdaQueryWrapper<WarehouseStation>()
                .eq(WarehouseStation::getStationType, "OUTBOUND").last("LIMIT 1"));
        if (stock.isEmpty() || station == null) throw BusinessException.conflict("演示数据不完整");
        List<DispatchTask> created = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Inventory item = stock.get(i % stock.size());
            created.add(dispatch.create(new DispatchService.TaskCommand(item.getShelfId(), station.getId(),
                    item.getSkuId(), 1, 1 + (i % 10)), traceId));
        }
        return created;
    }

    public DispatchTask fault(Long agvId, String traceId) {
        Long selected = agvId;
        if (selected == null) {
            DispatchTask active = tasks.selectOne(new LambdaQueryWrapper<DispatchTask>()
                    .in(DispatchTask::getStatus, "ASSIGNED", "RUNNING").orderByAsc(DispatchTask::getId).last("LIMIT 1"));
            if (active != null) selected = active.getAssignedAgvId();
        }
        if (selected == null) {
            Agv available = agvs.selectOne(new LambdaQueryWrapper<Agv>().ne(Agv::getStatus, "FAULT").orderByAsc(Agv::getId).last("LIMIT 1"));
            if (available != null) selected = available.getId();
        }
        if (selected == null) throw BusinessException.conflict("没有可注入故障的 AGV");
        return dispatch.faultAgv(selected, traceId);
    }
}
