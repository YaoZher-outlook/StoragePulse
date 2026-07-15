package com.storagepulse.dispatch;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.dispatch.mapper.DispatchTaskMapper;
import com.storagepulse.event.KafkaTopics;
import com.storagepulse.event.OutboxService;
import com.storagepulse.realtime.AgvStatePublisher;
import com.storagepulse.warehouse.domain.Agv;
import com.storagepulse.warehouse.mapper.AgvMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "storagepulse.simulation.enabled", havingValue = "true", matchIfMissing = true)
public class TaskSimulator {
    private final DispatchTaskMapper tasks;
    private final AgvMapper agvs;
    private final DispatchService dispatch;
    private final DispatchCoordinator coordinator;
    private final OutboxService outbox;
    private final AgvStatePublisher agvStates;
    private final ObjectMapper objectMapper;
    private final Map<Long, Integer> indexes = new ConcurrentHashMap<>();
    private final Set<Long> pickupPaused = ConcurrentHashMap.newKeySet();
    private final Map<Long, Long> assignments = new ConcurrentHashMap<>();

    @Scheduled(fixedDelayString = "${storagepulse.simulation.tick-ms:200}")
    @Transactional
    public void tick() {
        coordinator.exclusive(this::tickLocked);
    }

    private void tickLocked() {
        List<DispatchTask> active = tasks.selectList(new LambdaQueryWrapper<DispatchTask>()
                .in(DispatchTask::getStatus, "ASSIGNED", "RUNNING").orderByAsc(DispatchTask::getId));
        Set<Long> activeIds = new HashSet<>();
        active.forEach(task -> activeIds.add(task.getId()));
        indexes.keySet().removeIf(id -> !activeIds.contains(id));
        pickupPaused.removeIf(id -> !activeIds.contains(id));
        assignments.keySet().removeIf(id -> !activeIds.contains(id));
        for (DispatchTask task : active) advance(task);
    }

    private void advance(DispatchTask task) {
        if (task.getAssignedAgvId() == null || task.getRouteJson() == null) return;
        Agv agv = agvs.selectById(task.getAssignedAgvId());
        if (agv == null || "FAULT".equals(agv.getStatus()) || "OFFLINE".equals(agv.getStatus())) return;
        RoutePlan route = route(task.getRouteJson());
        Long previousAssignment = assignments.put(task.getId(), agv.getId());
        if (previousAssignment == null || !previousAssignment.equals(agv.getId())) {
            indexes.put(task.getId(), locate(route.points(), agv));
            pickupPaused.remove(task.getId());
        }
        int index = indexes.computeIfAbsent(task.getId(), id -> locate(route.points(), agv));

        if ("ASSIGNED".equals(task.getStatus())) {
            TaskStateMachine.requireTransition("ASSIGNED", "RUNNING");
            task.setStatus("RUNNING");
            task.setStartedAt(LocalDateTime.now());
            task.setUpdatedAt(LocalDateTime.now());
            tasks.updateById(task);
            dispatch.record(task, "TASK_RUNNING", Map.of("agvId", agv.getId()));
            outbox.enqueue(KafkaTopics.TASK_EVENTS, String.valueOf(task.getId()), "TASK_RUNNING",
                    String.valueOf(task.getId()), dispatch.nextSequence(task.getId()), task.getTraceId(), dispatch.taskPayload(task));
        }

        if (index >= route.points().size() - 1) {
            complete(task, agv);
            return;
        }
        if (index == route.pickupIndex() && pickupPaused.add(task.getId())) {
            agv.setStatus("PICKING");
            agv.setVersion(agv.getVersion() + 1);
            agv.setUpdatedAt(LocalDateTime.now());
            agvs.updateById(agv);
            telemetry(task, agv);
            return;
        }

        GridPoint next = route.points().get(index + 1);
        boolean occupied = agvs.selectList(new LambdaQueryWrapper<Agv>().ne(Agv::getId, agv.getId()))
                .stream().anyMatch(other -> other.getGridX() == next.x() && other.getGridY() == next.y());
        if (occupied) return;

        int nextIndex = index + 1;
        agv.setGridX(next.x());
        agv.setGridY(next.y());
        agv.setStatus(nextIndex < route.pickupIndex() ? "TO_PICK" : nextIndex == route.pickupIndex() ? "PICKING" : "TO_STATION");
        if (nextIndex % 5 == 0) agv.setBatteryLevel(Math.max(5, agv.getBatteryLevel() - 1));
        agv.setVersion(agv.getVersion() + 1);
        agv.setUpdatedAt(LocalDateTime.now());
        agvs.updateById(agv);
        indexes.put(task.getId(), nextIndex);
        telemetry(task, agv);

        if (nextIndex >= route.points().size() - 1) complete(task, agv);
    }

    private void complete(DispatchTask task, Agv agv) {
        DispatchTask current = tasks.selectById(task.getId());
        if (current == null || !"RUNNING".equals(current.getStatus())
                || !Objects.equals(current.getAssignedAgvId(), agv.getId())) return;
        task = current;
        TaskStateMachine.requireTransition(task.getStatus(), "COMPLETED");
        task.setStatus("COMPLETED");
        task.setCompletedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        tasks.updateById(task);
        agv.setStatus("IDLE");
        agv.setVersion(agv.getVersion() + 1);
        agv.setUpdatedAt(LocalDateTime.now());
        agvs.updateById(agv);
        dispatch.finishInventory(task);
        dispatch.record(task, "TASK_COMPLETED", Map.of("agvId", agv.getId()));
        outbox.enqueue(KafkaTopics.TASK_EVENTS, String.valueOf(task.getId()), "TASK_COMPLETED",
                String.valueOf(task.getId()), dispatch.nextSequence(task.getId()), task.getTraceId(), dispatch.taskPayload(task));
        indexes.remove(task.getId());
        pickupPaused.remove(task.getId());
        assignments.remove(task.getId());
        agvStates.publishAfterCommit(agv, null, true, task.getTraceId(), "TASK_COMPLETED", "AGV_STATE_CHANGED");
        dispatch.dispatchNextPending();
    }

    private void telemetry(DispatchTask task, Agv agv) {
        agvStates.publishAfterCommit(agv, task.getId(), false, task.getTraceId(), "SIMULATION_TICK", "AGV_TELEMETRY");
    }

    private int locate(List<GridPoint> points, Agv agv) {
        GridPoint current = new GridPoint(agv.getGridX(), agv.getGridY());
        for (int i = 0; i < points.size(); i++) if (points.get(i).equals(current)) return i;
        return 0;
    }

    private RoutePlan route(String json) {
        try { return objectMapper.readValue(json, RoutePlan.class); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Invalid route JSON", ex); }
    }
}
