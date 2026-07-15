package com.storagepulse.event;

public final class KafkaTopics {
    public static final String TASK_EVENTS = "storage.task-events.v1";
    public static final String TELEMETRY = "storage.telemetry.v1";
    public static final String TASK_EVENTS_DLT = TASK_EVENTS + ".DLT";
    public static final String TELEMETRY_DLT = TELEMETRY + ".DLT";
    private KafkaTopics() {}
}
