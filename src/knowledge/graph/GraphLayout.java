package knowledge.graph;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import knowledge.graph.GraphCanvas.Edge;
import knowledge.graph.GraphCanvas.Node;



/**
 * Force directed layout (Fruchterman-Reingold) for boxes of different sizes:
 * boxes repel each other, references pull them together, a weak gravity
 * keeps unconnected parts close, and overlapping boxes are pushed apart.
 * <p>
 * In big graphs boxes only repel boxes nearby, found on a grid, and
 * overlaps are found by sweeping the boxes from left to right: a step takes
 * about linear time, so thousands of boxes still move smoothly.
 */
final class GraphLayout {

    /** Preferred gap between connected boxes. */
    private static final double K = 70;
    /** Pull towards the origin per unit of distance. */
    private static final double GRAVITY = 0.1;
    private static final double MIN_GAP = 10;
    private static final double PADDING = 18;
    /** Up to this many boxes all pairs repel each other. */
    private static final int EXACT = 400;
    /** Grid cell size: boxes further apart than about this don't repel. */
    private static final double CELL = 6 * K;

    private final Random random = new Random(42);



    private static double radius(final Node node) {
        return (node.width + node.height) / 4.0;
    }

    /**
     * Moves the nodes one step.
     *
     * @param temperature maximal distance a node moves
     */
    void step(final List<Node> nodes, final List<Edge> edges, final double temperature) {
        for(final Node node : nodes) {
            node.dx = 0;
            node.dy = 0;
        }

        repulse(nodes);

        //attraction along references
        for(final Edge edge : edges) {
            final Node a = edge.from, b = edge.to;
            if(a == b) {
                continue;
            }
            final double dx = a.x - b.x, dy = a.y - b.y;
            final double d = Math.max(Math.sqrt(dx*dx + dy*dy), 0.01);
            final double gap = Math.max(d - radius(a) - radius(b), MIN_GAP);
            final double force = gap * gap / K;
            final double fx = dx / d * force, fy = dy / d * force;
            a.dx -= fx;
            a.dy -= fy;
            b.dx += fx;
            b.dy += fy;
        }

        //gravity, move limited by the temperature
        for(final Node node : nodes) {
            if(node.pinned) {
                continue;
            }
            node.dx -= node.x * GRAVITY;
            node.dy -= node.y * GRAVITY;
            final double length = Math.sqrt(node.dx*node.dx + node.dy*node.dy);
            if(length > 0) {
                final double move = Math.min(length, temperature);
                node.x += node.dx / length * move;
                node.y += node.dy / length * move;
            }
        }

        removeOverlaps(nodes);
    }

    private static long cell(final double x, final double y) {
        return ((long)Math.floor(x / CELL) << 32) ^ ((long)Math.floor(y / CELL) & 0xFFFFFFFFL);
    }

    /** Each pair of boxes repels, in big graphs those in the same or neighbouring grid cells. */
    private void repulse(final List<Node> nodes) {
        if(nodes.size() <= EXACT) {
            for(int i=0; i<nodes.size(); ++i) {
                for(int j=i+1; j<nodes.size(); ++j) {
                    repulse(nodes.get(i), nodes.get(j));
                }
            }
            return;
        }
        final Map<Long, List<Node>> grid = new HashMap<>();
        for(final Node node : nodes) {
            grid.computeIfAbsent(cell(node.x, node.y), k -> new ArrayList<>()).add(node);
        }
        for(final Map.Entry<Long, List<Node>> entry : grid.entrySet()) {
            final List<Node> here = entry.getValue();
            for(int i=0; i<here.size(); ++i) {
                for(int j=i+1; j<here.size(); ++j) {
                    repulse(here.get(i), here.get(j));
                }
            }
            //half of the neighbours, so each pair of cells is visited once
            final double x = here.get(0).x, y = here.get(0).y;
            for(final double[] offset : new double[][]{{1, -1}, {1, 0}, {1, 1}, {0, 1}}) {
                final List<Node> there = grid.get(cell(x + offset[0]*CELL, y + offset[1]*CELL));
                if(there != null) {
                    for(final Node a : here) {
                        for(final Node b : there) {
                            repulse(a, b);
                        }
                    }
                }
            }
        }
    }

    private void repulse(final Node a, final Node b) {
        double dx = a.x - b.x, dy = a.y - b.y;
        double d = Math.sqrt(dx*dx + dy*dy);
        if(d < 0.01) {
            dx = random.nextDouble() - 0.5;
            dy = random.nextDouble() - 0.5;
            d = Math.sqrt(dx*dx + dy*dy);
        }
        final double gap = Math.max(d - radius(a) - radius(b), MIN_GAP);
        final double force = K * K / gap;
        final double fx = dx / d * force, fy = dy / d * force;
        a.dx += fx;
        a.dy += fy;
        b.dx -= fx;
        b.dy -= fy;
    }

    /** Pushes overlapping boxes apart along the axis of least overlap. */
    void removeOverlaps(final List<Node> nodes) {
        //from left to right: a box can only overlap the next ones starting before its end
        final Node[] sorted = nodes.toArray(new Node[nodes.size()]);
        Arrays.sort(sorted, Comparator.comparingDouble(node -> node.x - node.width/2.0));
        for(int i=0; i<sorted.length; ++i) {
            final Node a = sorted[i];
            for(int j=i+1; j<sorted.length
                    && sorted[j].x - sorted[j].width/2.0 < a.x + a.width/2.0 + PADDING; ++j) {
                final Node b = sorted[j];
                if(a.pinned && b.pinned) {
                    continue;
                }
                final double dx = b.x - a.x, dy = b.y - a.y;
                final double ox = (a.width + b.width) / 2.0 + PADDING - Math.abs(dx);
                final double oy = (a.height + b.height) / 2.0 + PADDING - Math.abs(dy);
                if(ox<=0 || oy<=0) {
                    continue;
                }
                final double shareA = a.pinned ? 0 : b.pinned ? 1 : 0.5;
                final double shareB = 1 - shareA;
                if(ox < oy) {
                    final double sign = dx!=0 ? Math.signum(dx) : (random.nextBoolean() ? 1 : -1);
                    a.x -= sign * ox * shareA;
                    b.x += sign * ox * shareB;
                } else {
                    final double sign = dy!=0 ? Math.signum(dy) : (random.nextBoolean() ? 1 : -1);
                    a.y -= sign * oy * shareA;
                    b.y += sign * oy * shareB;
                }
            }
        }
    }
}
