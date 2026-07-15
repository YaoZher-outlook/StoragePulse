package com.storagepulse.dispatch;

import org.springframework.stereotype.Component;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Component
public class AgvSelector {
    public Optional<Candidate> select(List<Candidate> candidates) {
        return candidates.stream().min(Comparator.comparingInt(Candidate::routeCost)
                .thenComparing(Comparator.comparingInt(Candidate::batteryLevel).reversed())
                .thenComparingLong(Candidate::agvId));
    }

    public record Candidate(long agvId, int routeCost, int batteryLevel, List<GridPoint> pickupPath) {}
}
