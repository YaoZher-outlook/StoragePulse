package com.storagepulse.realtime;

import org.springframework.stereotype.Component;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class TelemetrySequenceGuard {
    private final ConcurrentMap<Long, Long> latest = new ConcurrentHashMap<>();

    public boolean accept(long agvId, long sequence) {
        final boolean[] accepted = {false};
        latest.compute(agvId, (id, previous) -> {
            if (previous == null || sequence > previous) {
                accepted[0] = true;
                return sequence;
            }
            return previous;
        });
        return accepted[0];
    }
}
