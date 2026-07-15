package com.storagepulse.dispatch;

import com.storagepulse.shared.BusinessException;
import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.assertj.core.api.Assertions.*;

class AStarPathfinderTest {
    private final AStarPathfinder pathfinder = new AStarPathfinder();

    @Test
    void findsShortestPathOnEastboundLane() {
        List<GridPoint> path = pathfinder.findPath(new GridPoint(0, 2), new GridPoint(5, 2), Set.of());
        assertThat(path).hasSize(6).startsWith(new GridPoint(0, 2)).endsWith(new GridPoint(5, 2));
    }

    @Test
    void routesAroundShelfObstacle() {
        GridPoint obstacle = new GridPoint(2, 2);
        List<GridPoint> path = pathfinder.findPath(new GridPoint(0, 2), new GridPoint(5, 2), Set.of(obstacle));
        assertThat(path).doesNotContain(obstacle).startsWith(new GridPoint(0, 2)).endsWith(new GridPoint(5, 2));
        assertThat(path.size()).isGreaterThan(6);
    }

    @Test
    void rejectsUnreachableDestination() {
        Set<GridPoint> wall = new HashSet<>();
        for (int y = 0; y < AStarPathfinder.HEIGHT; y++) wall.add(new GridPoint(1, y));
        assertThatThrownBy(() -> pathfinder.findPath(new GridPoint(0, 2), new GridPoint(2, 2), wall))
                .isInstanceOf(BusinessException.class).hasMessageContaining("不可达");
    }
}
