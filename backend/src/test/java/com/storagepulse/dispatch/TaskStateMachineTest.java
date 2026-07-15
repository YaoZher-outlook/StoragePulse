package com.storagepulse.dispatch;

import com.storagepulse.shared.BusinessException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class TaskStateMachineTest {
    @Test void permitsHappyPath() {
        assertThatCode(() -> {
            TaskStateMachine.requireTransition("PENDING", "ASSIGNED");
            TaskStateMachine.requireTransition("ASSIGNED", "RUNNING");
            TaskStateMachine.requireTransition("RUNNING", "COMPLETED");
        }).doesNotThrowAnyException();
    }

    @Test void rejectsTerminalStateTransition() {
        assertThatThrownBy(() -> TaskStateMachine.requireTransition("COMPLETED", "RUNNING"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("非法任务状态流转");
    }
}
