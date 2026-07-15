package com.storagepulse.dispatch;

import com.storagepulse.shared.BusinessException;
import java.util.Map;
import java.util.Set;

public final class TaskStateMachine {
    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "PENDING", Set.of("ASSIGNED", "CANCELLED", "FAILED"),
            "REQUEUED", Set.of("PENDING", "ASSIGNED", "CANCELLED", "FAILED"),
            "ASSIGNED", Set.of("RUNNING", "REQUEUED", "CANCELLED", "FAILED"),
            "RUNNING", Set.of("COMPLETED", "REQUEUED", "CANCELLED", "FAILED"),
            "COMPLETED", Set.of(), "CANCELLED", Set.of(), "FAILED", Set.of());

    private TaskStateMachine() {}

    public static void requireTransition(String from, String to) {
        if (!ALLOWED.getOrDefault(from, Set.of()).contains(to)) {
            throw BusinessException.conflict("非法任务状态流转: " + from + " -> " + to);
        }
    }
}
