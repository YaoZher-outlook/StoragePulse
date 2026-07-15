package com.storagepulse.dispatch;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.storagepulse.alert.AlertService;
import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.dispatch.domain.TaskEvent;
import com.storagepulse.dispatch.mapper.DispatchTaskMapper;
import com.storagepulse.dispatch.mapper.TaskEventMapper;
import com.storagepulse.event.KafkaTopics;
import com.storagepulse.event.OutboxService;
import com.storagepulse.realtime.AgvStatePublisher;
import com.storagepulse.shared.BusinessException;
import com.storagepulse.system.SystemMetricsService;
import com.storagepulse.warehouse.domain.*;
import com.storagepulse.warehouse.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DispatchService {
    private final DispatchTaskMapper tasks;
    private final TaskEventMapper taskEvents;
    private final AgvMapper agvs;
    private final ShelfMapper shelves;
    private final WarehouseStationMapper stations;
    private final InventoryMapper inventory;
    private final AStarPathfinder pathfinder;
    private final AgvSelector selector;
    private final StationDockPlanner dockPlanner;
    private final DispatchCoordinator coordinator;
    private final OutboxService outbox;
    private final ObjectMapper objectMapper;
    private final AlertService alerts;
    private final AgvStatePublisher agvStates;
    private final SystemMetricsService metrics;

    public List<DispatchTask> list() {
        return tasks.selectList(new LambdaQueryWrapper<DispatchTask>()
                .orderByDesc(DispatchTask::getPriority).orderByDesc(DispatchTask::getCreatedAt));
    }

    public DispatchTask requireTask(Long id) {
        DispatchTask task = tasks.selectById(id);
        if (task == null) throw BusinessException.notFound("调度任务不存在");
        return task;
    }

    @Transactional
    public DispatchTask dispatchNextPending() {
        return coordinator.exclusive(this::dispatchNextPendingLocked);
    }

    private DispatchTask dispatchNextPendingLocked() {
        DispatchTask next = tasks.selectOne(new LambdaQueryWrapper<DispatchTask>()
                .eq(DispatchTask::getStatus, "PENDING")
                .orderByDesc(DispatchTask::getPriority).orderByAsc(DispatchTask::getCreatedAt).last("LIMIT 1"));
        return next == null ? null : dispatch(next.getId());
    }

    @Transactional
    public DispatchTask create(TaskCommand command, String traceId) {
        Shelf shelf = shelves.selectById(command.shelfId());
        if (shelf == null || !Boolean.TRUE.equals(shelf.getEnabled())) throw BusinessException.notFound("可用货架不存在");
        if (stations.selectById(command.stationId()) == null) throw BusinessException.notFound("工作站不存在");
        if (command.skuId() != null) reserve(command.shelfId(), command.skuId(), command.quantity());

        DispatchTask task = new DispatchTask();
        task.setTaskNo("SP-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase());
        task.setShelfId(command.shelfId());
        task.setStationId(command.stationId());
        task.setSkuId(command.skuId());
        task.setQuantity(command.quantity());
        task.setPriority(command.priority());
        task.setStatus("PENDING");
        task.setTraceId(traceId);
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        tasks.insert(task);
        record(task, "TASK_CREATED", Map.of("status", task.getStatus()));
        outbox.enqueue(KafkaTopics.TASK_EVENTS, String.valueOf(task.getId()), "TASK_CREATED",
                String.valueOf(task.getId()), nextSequence(task.getId()), traceId, taskPayload(task));
        return task;
    }

    @Transactional
    public DispatchTask dispatch(Long taskId) {
        return coordinator.exclusive(() -> dispatchLocked(taskId));
    }

    private DispatchTask dispatchLocked(Long taskId) {
        long started = System.nanoTime();
        DispatchTask task = requireTask(taskId);
        if (!Set.of("PENDING", "REQUEUED").contains(task.getStatus())) return task;
        Shelf shelf = shelves.selectById(task.getShelfId());
        WarehouseStation station = stations.selectById(task.getStationId());
        if (shelf == null || station == null) throw BusinessException.conflict("任务目标已被删除");

        Set<GridPoint> obstacles = new HashSet<>();
        for (Shelf value : shelves.selectList(new LambdaQueryWrapper<Shelf>().eq(Shelf::getEnabled, true)))
            obstacles.add(new GridPoint(value.getGridX(), value.getGridY()));
        for (Agv value : agvs.selectList(new LambdaQueryWrapper<Agv>().in(Agv::getStatus, "FAULT", "OFFLINE")))
            obstacles.add(new GridPoint(value.getGridX(), value.getGridY()));
        GridPoint pickup = pickupPoint(shelf, obstacles);

        List<AgvSelector.Candidate> candidates = new ArrayList<>();
        for (Agv agv : agvs.selectList(new LambdaQueryWrapper<Agv>()
                .eq(Agv::getStatus, "IDLE").eq(Agv::getEnabled, true).gt(Agv::getBatteryLevel, 10))) {
            try {
                List<GridPoint> path = pathfinder.findPath(new GridPoint(agv.getGridX(), agv.getGridY()), pickup, obstacles);
                candidates.add(new AgvSelector.Candidate(agv.getId(), path.size() - 1, agv.getBatteryLevel(), path));
            } catch (BusinessException unreachable) {
                // Try the other idle vehicles; a single blocked vehicle must not reject the task.
            }
        }

        Optional<AgvSelector.Candidate> selected = selector.select(candidates);
        if (selected.isEmpty()) {
            if ("REQUEUED".equals(task.getStatus())) {
                TaskStateMachine.requireTransition("REQUEUED", "PENDING");
                task.setStatus("PENDING");
                task.setUpdatedAt(LocalDateTime.now());
                tasks.updateById(task);
                record(task, "TASK_PENDING", Map.of("reason", "NO_AVAILABLE_AGV"));
                outbox.enqueue(KafkaTopics.TASK_EVENTS, String.valueOf(task.getId()), "TASK_PENDING",
                        String.valueOf(task.getId()), nextSequence(task.getId()), task.getTraceId(), taskPayload(task));
            }
            return task;
        }

        Agv agv = agvs.selectById(selected.get().agvId());
        List<GridPoint> route = new ArrayList<>(selected.get().pickupPath());
        int pickupIndex = route.size() - 1;
        GridPoint deliveryDock = dockPlanner.deliveryPoint(station, agv.getId(), obstacles);
        List<GridPoint> toStation = pathfinder.findPath(pickup, deliveryDock, obstacles);
        route.addAll(toStation.subList(1, toStation.size()));

        TaskStateMachine.requireTransition(task.getStatus(), "ASSIGNED");
        task.setStatus("ASSIGNED");
        task.setAssignedAgvId(agv.getId());
        task.setAssignedAt(LocalDateTime.now());
        task.setRouteJson(json(new RoutePlan(route, pickupIndex)));
        task.setUpdatedAt(LocalDateTime.now());
        tasks.updateById(task);

        agv.setStatus("TO_PICK");
        agv.setVersion(agv.getVersion() + 1);
        agv.setUpdatedAt(LocalDateTime.now());
        agvs.updateById(agv);
        agvStates.publishAfterCommit(agv, task.getId(), false, task.getTraceId(), "TASK_ASSIGNED", "AGV_STATE_CHANGED");
        record(task, "TASK_ASSIGNED", Map.of("agvId", agv.getId(), "routeLength", route.size(),
                "deliveryX", deliveryDock.x(), "deliveryY", deliveryDock.y()));
        outbox.enqueue(KafkaTopics.TASK_EVENTS, String.valueOf(task.getId()), "TASK_ASSIGNED",
                String.valueOf(task.getId()), nextSequence(task.getId()), task.getTraceId(), taskPayload(task));
        metrics.dispatchTook((System.nanoTime() - started) / 1_000_000);
        return task;
    }

    @Transactional
    public DispatchTask cancel(Long id) {
        return coordinator.exclusive(() -> cancelLocked(id));
    }

    private DispatchTask cancelLocked(Long id) {
        DispatchTask task = requireTask(id);
        TaskStateMachine.requireTransition(task.getStatus(), "CANCELLED");
        String previous = task.getStatus();
        task.setStatus("CANCELLED");
        task.setUpdatedAt(LocalDateTime.now());
        tasks.updateById(task);
        releaseReservation(task);
        releaseAgv(task.getAssignedAgvId(), task.getTraceId(), "TASK_CANCELLED");
        record(task, "TASK_CANCELLED", Map.of("previousStatus", previous));
        outbox.enqueue(KafkaTopics.TASK_EVENTS, String.valueOf(task.getId()), "TASK_CANCELLED",
                String.valueOf(task.getId()), nextSequence(task.getId()), task.getTraceId(), taskPayload(task));
        return task;
    }

    @Transactional
    public DispatchTask faultAgv(Long agvId, String traceId) {
        return coordinator.exclusive(() -> faultAgvLocked(agvId, traceId));
    }

    private DispatchTask faultAgvLocked(Long agvId, String traceId) {
        Agv agv = agvs.selectById(agvId);
        if (agv == null) throw BusinessException.notFound("AGV 不存在");
        if ("FAULT".equals(agv.getStatus())) {
            DispatchTask current = activeTask(agvId).orElse(null);
            alerts.createOnce(agvId, current == null ? null : current.getId(), "AGV_FAULT", "CRITICAL",
                    agv.getCode() + " 已处于故障状态", traceId);
            return current;
        }
        agv.setStatus("FAULT");
        agv.setVersion(agv.getVersion() + 1);
        agv.setUpdatedAt(LocalDateTime.now());
        agvs.updateById(agv);

        DispatchTask task = activeTask(agvId).orElse(null);
        if (task != null) {
            TaskStateMachine.requireTransition(task.getStatus(), "REQUEUED");
            task.setStatus("REQUEUED");
            task.setAssignedAgvId(null);
            task.setRouteJson(null);
            task.setUpdatedAt(LocalDateTime.now());
            tasks.updateById(task);
            record(task, "TASK_REQUEUED", Map.of("failedAgvId", agvId));
            outbox.enqueue(KafkaTopics.TASK_EVENTS, String.valueOf(task.getId()), "TASK_REQUEUED",
                    String.valueOf(task.getId()), nextSequence(task.getId()), task.getTraceId(), taskPayload(task));
        }
        alerts.createOnce(agvId, task == null ? null : task.getId(), "AGV_FAULT", "CRITICAL",
                agv.getCode() + " 模拟故障，已触发任务改派", traceId);
        agvStates.publishAfterCommit(agv, null, true, traceId, "AGV_FAULT", "AGV_STATE_CHANGED");
        return task;
    }

    @Transactional
    public Agv recoverAgv(Long id, String traceId) {
        return coordinator.exclusive(() -> recoverAgvLocked(id, traceId));
    }

    private Agv recoverAgvLocked(Long id, String traceId) {
        Agv agv = agvs.selectById(id);
        if (agv == null) throw BusinessException.notFound("AGV 不存在");
        if (!Set.of("FAULT", "OFFLINE").contains(agv.getStatus())) throw BusinessException.conflict("AGV 当前不需要恢复");
        agv.setStatus("IDLE");
        agv.setVersion(agv.getVersion() + 1);
        agv.setUpdatedAt(LocalDateTime.now());
        agvs.updateById(agv);
        alerts.resolveAgvAlerts(id);
        agvStates.publishAfterCommit(agv, null, true, traceId, "AGV_RECOVERED", "AGV_STATE_CHANGED");
        return agv;
    }

    public void record(DispatchTask task, String type, Map<String, Object> detail) {
        TaskEvent event = new TaskEvent();
        event.setTaskId(task.getId());
        event.setEventType(type);
        event.setDetailJson(json(detail));
        event.setTraceId(task.getTraceId());
        event.setOccurredAt(LocalDateTime.now());
        taskEvents.insert(event);
    }

    public long nextSequence(Long taskId) {
        return taskEvents.selectCount(new LambdaQueryWrapper<TaskEvent>().eq(TaskEvent::getTaskId, taskId));
    }

    public Map<String, Object> taskPayload(DispatchTask task) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskId", task.getId());
        payload.put("taskNo", task.getTaskNo());
        payload.put("status", task.getStatus());
        payload.put("shelfId", task.getShelfId());
        payload.put("stationId", task.getStationId());
        payload.put("skuId", task.getSkuId());
        payload.put("quantity", task.getQuantity());
        payload.put("priority", task.getPriority());
        payload.put("agvId", task.getAssignedAgvId());
        payload.put("assignedAgvId", task.getAssignedAgvId());
        payload.put("assignmentCleared", task.getAssignedAgvId() == null);
        payload.put("routeJson", task.getRouteJson());
        if (task.getRouteJson() != null) {
            try {
                var route = objectMapper.readTree(task.getRouteJson());
                payload.put("route", route);
                payload.put("pickupIndex", route.path("pickupIndex").asInt());
            } catch (JsonProcessingException invalidRoute) {
                throw new IllegalStateException("Invalid task route JSON", invalidRoute);
            }
        }
        payload.put("traceId", task.getTraceId());
        payload.put("createdAt", task.getCreatedAt());
        payload.put("assignedAt", task.getAssignedAt());
        payload.put("startedAt", task.getStartedAt());
        payload.put("completedAt", task.getCompletedAt());
        payload.put("updatedAt", task.getUpdatedAt());
        return payload;
    }

    public void finishInventory(DispatchTask task) {
        if (task.getSkuId() == null) return;
        if (inventory.consumeReserved(task.getShelfId(), task.getSkuId(), task.getQuantity()) != 1)
            throw BusinessException.conflict("库存预留状态异常，任务暂不能完成");
    }

    private Optional<DispatchTask> activeTask(Long agvId) {
        return Optional.ofNullable(tasks.selectOne(new LambdaQueryWrapper<DispatchTask>()
                .eq(DispatchTask::getAssignedAgvId, agvId).in(DispatchTask::getStatus, "ASSIGNED", "RUNNING").last("LIMIT 1")));
    }
    private GridPoint pickupPoint(Shelf shelf, Set<GridPoint> obstacles) {
        List<GridPoint> options = List.of(new GridPoint(shelf.getGridX() - 1, shelf.getGridY()),
                new GridPoint(shelf.getGridX() + 1, shelf.getGridY()), new GridPoint(shelf.getGridX(), shelf.getGridY() - 1),
                new GridPoint(shelf.getGridX(), shelf.getGridY() + 1));
        return options.stream().filter(p -> p.x() >= 0 && p.x() < AStarPathfinder.WIDTH && p.y() >= 0 && p.y() < AStarPathfinder.HEIGHT)
                .filter(p -> !obstacles.contains(p)).findFirst().orElseThrow(() -> BusinessException.conflict("货架取货点被阻塞"));
    }
    private void reserve(Long shelfId, Long skuId, int quantity) {
        if (inventory.reserveAvailable(shelfId, skuId, quantity) != 1)
            throw BusinessException.conflict("可用库存不足");
    }
    private void releaseReservation(DispatchTask task) {
        if (task.getSkuId() == null) return;
        if (inventory.releaseReserved(task.getShelfId(), task.getSkuId(), task.getQuantity()) != 1)
            throw BusinessException.conflict("库存预留状态异常，任务暂不能取消");
    }
    private void releaseAgv(Long id, String traceId, String reason) {
        if (id == null) return;
        Agv agv = agvs.selectById(id);
        if (agv != null && !"FAULT".equals(agv.getStatus())) {
            agv.setStatus("IDLE");
            agv.setVersion(agv.getVersion() + 1);
            agv.setUpdatedAt(LocalDateTime.now());
            agvs.updateById(agv);
            agvStates.publishAfterCommit(agv, null, true, traceId, reason, "AGV_STATE_CHANGED");
        }
    }
    private String json(Object value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("JSON serialization failed", ex); }
    }

    public record TaskCommand(Long shelfId, Long stationId, Long skuId, int quantity, int priority) {}
}
