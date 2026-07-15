package com.storagepulse.dispatch;

import java.util.List;

public record RoutePlan(List<GridPoint> points, int pickupIndex) {
    public RoutePlan {
        points = List.copyOf(points);
        if (points.isEmpty()) throw new IllegalArgumentException("route must not be empty");
        if (pickupIndex < 0 || pickupIndex >= points.size()) throw new IllegalArgumentException("invalid pickupIndex");
    }
}
