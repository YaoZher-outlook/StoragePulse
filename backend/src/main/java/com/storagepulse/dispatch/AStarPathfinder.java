package com.storagepulse.dispatch;

import com.storagepulse.shared.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class AStarPathfinder {
    public static final int WIDTH = 32;
    public static final int HEIGHT = 22;

    public List<GridPoint> findPath(GridPoint start, GridPoint goal, Set<GridPoint> obstacles) {
        if (!inside(start) || !inside(goal)) throw new IllegalArgumentException("point outside warehouse grid");
        Set<GridPoint> blocked = new HashSet<>(obstacles);
        blocked.remove(start);
        blocked.remove(goal);

        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingInt(Node::f));
        Map<GridPoint, Integer> cost = new HashMap<>();
        Map<GridPoint, GridPoint> parent = new HashMap<>();
        cost.put(start, 0);
        open.add(new Node(start, start.manhattan(goal)));

        while (!open.isEmpty()) {
            GridPoint current = open.poll().point();
            if (current.equals(goal)) return reconstruct(parent, goal);
            int nextCost = cost.get(current) + 1;
            for (GridPoint next : neighbours(current)) {
                if (blocked.contains(next) || nextCost >= cost.getOrDefault(next, Integer.MAX_VALUE)) continue;
                cost.put(next, nextCost);
                parent.put(next, current);
                open.add(new Node(next, nextCost + next.manhattan(goal)));
            }
        }
        throw new BusinessException(HttpStatus.CONFLICT, "PATH_UNREACHABLE", "目标货位当前不可达");
    }

    private List<GridPoint> neighbours(GridPoint p) {
        List<GridPoint> result = new ArrayList<>(4);
        // Horizontal aisles are one-way: even rows eastbound, odd rows westbound.
        int direction = p.y() % 2 == 0 ? 1 : -1;
        GridPoint horizontal = new GridPoint(p.x() + direction, p.y());
        if (inside(horizontal)) result.add(horizontal);
        GridPoint up = new GridPoint(p.x(), p.y() + 1);
        GridPoint down = new GridPoint(p.x(), p.y() - 1);
        if (inside(up)) result.add(up);
        if (inside(down)) result.add(down);
        return result;
    }

    private boolean inside(GridPoint p) {
        return p.x() >= 0 && p.x() < WIDTH && p.y() >= 0 && p.y() < HEIGHT;
    }

    private List<GridPoint> reconstruct(Map<GridPoint, GridPoint> parent, GridPoint goal) {
        LinkedList<GridPoint> path = new LinkedList<>();
        GridPoint current = goal;
        path.addFirst(current);
        while (parent.containsKey(current)) {
            current = parent.get(current);
            path.addFirst(current);
        }
        return path;
    }

    private record Node(GridPoint point, int f) {}
}
