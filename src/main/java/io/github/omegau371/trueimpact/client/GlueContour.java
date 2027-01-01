package io.github.omegau371.trueimpact.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Silhouette edges of the cells connected by each type of glue. */
final class GlueContour {
    private static final float OUT = .508f;
    private static final int[] SIGNS = {-1, 1};

    private GlueContour() {}

    record Cell(int x, int y, int z) {
        Cell offset(int dx, int dy, int dz) {
            return new Cell(x + dx, y + dy, z + dz);
        }

        Cell step(int axis, int sign) {
            return offset(axis == 0 ? sign : 0, axis == 1 ? sign : 0, axis == 2 ? sign : 0);
        }
    }

    record Bond(Cell a, Cell b, int kind) {}
    record Group(int kind, Set<Cell> cells) {}
    // Local to the block centre. Never add a plot coordinate to a float.
    record Edge(Cell pos, int kind, float x0, float y0, float z0, float x1, float y1, float z1) {}

    static List<Group> groups(List<Bond> bonds) {
        var graphs = new LinkedHashMap<Integer, Map<Cell, List<Cell>>>();
        for (var bond : bonds) {
            var graph = graphs.computeIfAbsent(bond.kind(), ignored -> new LinkedHashMap<>());
            graph.computeIfAbsent(bond.a, ignored -> new ArrayList<>()).add(bond.b);
            graph.computeIfAbsent(bond.b, ignored -> new ArrayList<>()).add(bond.a);
        }
        var groups = new ArrayList<Group>();
        graphs.forEach((kind, graph) -> {
            // Touching groups remain separate unless a painted seam actually connects them.
            var queue = new ArrayDeque<Cell>();
            while (!graph.isEmpty()) {
                var cells = new LinkedHashSet<Cell>();
                var root = graph.keySet().iterator().next();
                cells.add(root);
                queue.add(root);
                while (!queue.isEmpty()) {
                    var pos = queue.remove();
                    for (var next : graph.remove(pos)) {
                        if (cells.add(next)) queue.add(next);
                    }
                }
                groups.add(new Group(kind, cells));
            }
        });
        return List.copyOf(groups);
    }

    static List<Edge> outline(List<Group> groups) {
        var edges = new ArrayList<Edge>();
        for (var group : groups) {
            for (var pos : group.cells) trace(pos, group.kind, group.cells, edges);
        }
        return List.copyOf(edges);
    }

    private static void trace(Cell pos, int kind, Set<Cell> cells, List<Edge> edges) {
        for (int axis = 0; axis < 3; axis++) {
            // Join consecutive segments at the cell boundary, extending only the exposed ends.
            float lo = cells.contains(pos.step(axis, -1)) ? -.5f : -OUT;
            float hi = cells.contains(pos.step(axis, 1)) ? .5f : OUT;
            int first = (axis + 1) % 3, second = (axis + 2) % 3;
            for (int u : SIGNS) for (int v : SIGNS) {
                var side = pos.step(first, u);
                boolean a = cells.contains(side), b = cells.contains(pos.step(second, v));
                // One neighbour is a flat face. Two form a re-entrant edge only at a missing diagonal.
                if (a != b || (a && cells.contains(side.step(second, v)))) continue;
                float s = u * OUT, t = v * OUT;
                edges.add(switch (axis) {
                    case 0 -> new Edge(pos, kind, lo, s, t, hi, s, t);
                    case 1 -> new Edge(pos, kind, t, lo, s, t, hi, s);
                    default -> new Edge(pos, kind, s, t, lo, s, t, hi);
                });
            }
        }
    }
}
