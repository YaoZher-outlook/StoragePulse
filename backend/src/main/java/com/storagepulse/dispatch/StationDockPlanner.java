package com.storagepulse.dispatch;

import com.storagepulse.shared.BusinessException;
import com.storagepulse.warehouse.domain.WarehouseStation;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Component
public class StationDockPlanner {
    private static final List<GridPoint> OFFSETS = List.of(
            new GridPoint(0, 0), new GridPoint(-1, 0), new GridPoint(1, 0),
            new GridPoint(0, -1), new GridPoint(0, 1));

    public GridPoint deliveryPoint(WarehouseStation station, long agvId, Set<GridPoint> obstacles) {
        List<GridPoint> docks = availableDocks(station, obstacles);
        if (docks.isEmpty()) throw BusinessException.conflict("工作站周边没有可用交付泊位");
        return docks.get(Math.floorMod(agvId - 1, docks.size()));
    }

    public List<GridPoint> availableDocks(WarehouseStation station, Set<GridPoint> obstacles) {
        List<GridPoint> result = new ArrayList<>();
        for (GridPoint offset : OFFSETS) {
            GridPoint point = new GridPoint(station.getGridX() + offset.x(), station.getGridY() + offset.y());
            if (point.x() >= 0 && point.x() < AStarPathfinder.WIDTH && point.y() >= 0 && point.y() < AStarPathfinder.HEIGHT
                    && !obstacles.contains(point)) result.add(point);
        }
        return List.copyOf(result);
    }
}
