package com.storagepulse.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.storagepulse.event.EventEnvelope;
import com.storagepulse.warehouse.domain.Agv;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AgvStatePublisherTest {
    @Test
    void usesOneMonotonicSequenceAndExplicitlyClearsFinalTask() {
        @SuppressWarnings("unchecked") KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        AgvStatePublisher publisher = new AgvStatePublisher(kafka, new ObjectMapper());
        Agv agv = new Agv();
        agv.setId(5L); agv.setCode("AGV-05"); agv.setName("Pulse 5");
        agv.setGridX(4); agv.setGridY(8); agv.setBatteryLevel(70); agv.setStatus("TO_STATION"); agv.setVersion(20L);

        EventEnvelope moving = publisher.envelope(agv, 88L, false, "trace", "SIMULATION_TICK", "AGV_TELEMETRY");
        agv.setStatus("IDLE"); agv.setVersion(21L);
        EventEnvelope idle = publisher.envelope(agv, null, true, "trace", "TASK_COMPLETED", "AGV_STATE_CHANGED");

        assertThat(idle.sequence()).isGreaterThan(moving.sequence());
        assertThat(idle.payload()).containsEntry("assignmentCleared", true).containsKey("taskId");
        assertThat(idle.payload().get("taskId")).isNull();
    }
}
