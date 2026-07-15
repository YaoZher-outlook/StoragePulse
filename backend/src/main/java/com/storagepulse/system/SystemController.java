package com.storagepulse.system;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.storagepulse.alert.domain.Alert;
import com.storagepulse.alert.mapper.AlertMapper;
import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.dispatch.domain.TaskEvent;
import com.storagepulse.dispatch.mapper.DispatchTaskMapper;
import com.storagepulse.dispatch.mapper.TaskEventMapper;
import com.storagepulse.warehouse.domain.*;
import com.storagepulse.warehouse.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SystemController {
    private final AgvMapper agvs;
    private final ShelfMapper shelves;
    private final InventoryMapper inventory;
    private final SkuMapper skus;
    private final WarehouseStationMapper stations;
    private final DispatchTaskMapper tasks;
    private final TaskEventMapper taskEvents;
    private final AlertMapper alerts;
    private final SystemMetricsService metrics;

    @GetMapping("/dashboard/snapshot")
    public Map<String, Object> snapshot() {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("serverTime", Instant.now());
        value.put("agvs", agvs.selectList(new LambdaQueryWrapper<Agv>().orderByAsc(Agv::getCode)));
        value.put("shelves", shelves.selectList(new LambdaQueryWrapper<Shelf>().orderByAsc(Shelf::getCode)));
        value.put("inventory", inventory.selectList(new LambdaQueryWrapper<Inventory>()));
        value.put("skus", skus.selectList(new LambdaQueryWrapper<Sku>().orderByAsc(Sku::getCode)));
        value.put("stations", stations.selectList(new LambdaQueryWrapper<WarehouseStation>().orderByAsc(WarehouseStation::getCode)));
        value.put("tasks", tasks.selectList(new LambdaQueryWrapper<DispatchTask>().orderByDesc(DispatchTask::getCreatedAt).last("LIMIT 100")));
        value.put("alerts", alerts.selectList(new LambdaQueryWrapper<Alert>().eq(Alert::getStatus, "OPEN").orderByDesc(Alert::getCreatedAt)));
        value.put("metrics", metrics.snapshot());
        return value;
    }

    @GetMapping("/events")
    public List<TimelineItem> events(@RequestParam(defaultValue = "200") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        List<TimelineItem> result = new ArrayList<>();
        taskEvents.selectList(new LambdaQueryWrapper<TaskEvent>().orderByDesc(TaskEvent::getOccurredAt).last("LIMIT " + safeLimit))
                .forEach(event -> result.add(new TimelineItem("TASK", event.getEventType(), event.getTaskId(), event.getDetailJson(), event.getTraceId(), event.getOccurredAt())));
        alerts.selectList(new LambdaQueryWrapper<Alert>().orderByDesc(Alert::getCreatedAt).last("LIMIT " + safeLimit))
                .forEach(alert -> result.add(new TimelineItem("ALERT", alert.getAlertType(), alert.getTaskId(), alert.getMessage(), alert.getTraceId(), alert.getCreatedAt())));
        return result.stream().sorted(Comparator.comparing(TimelineItem::occurredAt).reversed()).limit(safeLimit).toList();
    }

    @GetMapping("/system/metrics") public Map<String, Object> metrics() { return metrics.snapshot(); }

    public record TimelineItem(String kind, String eventType, Long taskId, String detail,
                               String traceId, LocalDateTime occurredAt) {}
}
