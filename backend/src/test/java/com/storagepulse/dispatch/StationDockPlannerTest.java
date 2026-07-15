package com.storagepulse.dispatch;

import com.storagepulse.warehouse.domain.WarehouseStation;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class StationDockPlannerTest {
    @Test
    void fiveVehiclesConvergeOnDistinctDocksAtTheSameStation() {
        WarehouseStation station = new WarehouseStation();
        station.setGridX(20); station.setGridY(10);
        StationDockPlanner planner = new StationDockPlanner();
        Set<GridPoint> occupiedAfterDelivery = new HashSet<>();

        for (long agvId = 1; agvId <= 5; agvId++) {
            GridPoint dock = planner.deliveryPoint(station, agvId, Set.of());
            assertThat(occupiedAfterDelivery.add(dock)).as("AGV %s receives a unique dock", agvId).isTrue();
            assertThat(dock.manhattan(new GridPoint(20, 10))).isLessThanOrEqualTo(1);
        }
        assertThat(occupiedAfterDelivery).hasSize(5);
    }
}
