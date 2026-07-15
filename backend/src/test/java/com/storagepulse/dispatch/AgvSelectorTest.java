package com.storagepulse.dispatch;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class AgvSelectorTest {
    @Test
    void selectsLowestRouteCostThenHighestBattery() {
        AgvSelector selector = new AgvSelector();
        List<GridPoint> route = List.of(new GridPoint(0, 0));
        AgvSelector.Candidate selected = selector.select(List.of(
                new AgvSelector.Candidate(1, 8, 95, route),
                new AgvSelector.Candidate(2, 4, 60, route),
                new AgvSelector.Candidate(3, 4, 90, route))).orElseThrow();
        assertThat(selected.agvId()).isEqualTo(3);
    }
}
