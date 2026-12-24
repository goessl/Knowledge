package knowledge.graph;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.ToolTipManager;
import knowledge.evidence.Evidence;
import knowledge.schema.Type;
import knowledge.schema.Schema;
import static knowledge.evidence.Describer.escape;



/**
 * Draws the knowledge graph: entities as boxes, references as labelled
 * arrows. Boxes can be dragged (they stay where they are put), the
 * background panned, the view zoomed with the mouse wheel.
 */
final class GraphCanvas extends JComponent {

    interface Callback {
        void selectionChanged();
        /** Right click at x, y: none by default. */
        default void popup(final int x, final int y) { }
        /** Double click on the entity, at x, y. */
        void activated(Entity entity, int x, int y);
    }

    static final class Node {
        final Entity entity;
        final List<String> lines = new ArrayList<>();
        final List<Boolean> conflicts = new ArrayList<>();
        String badge;
        double x, y, dx, dy;
        int width, height;
        boolean pinned;

        Node(final Entity entity) {
            this.entity = entity;
        }

        boolean contains(final double wx, final double wy) {
            return Math.abs(wx - x) <= width/2.0 && Math.abs(wy - y) <= height/2.0;
        }
    }

    static final class Edge {
        final Node from, to;
        final String label;
        final boolean conflict;

        Edge(final Node from, final Node to, final String label, final boolean conflict) {
            this.from = from;
            this.to = to;
            this.label = label;
            this.conflict = conflict;
        }
    }



    private static final int MIN_WIDTH = 90, MAX_WIDTH = 300, MAX_VALUE_LENGTH = 40;
    private static final double MIN_SCALE = 0.08, MAX_SCALE = 4;
    /** below it {@link #reveal} zooms in, to read the revealed box */
    private static final double READABLE_SCALE = 0.75;
    /** what's left of boxes and lines not matching a search */
    private static final AlphaComposite FADED = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.18f);
    private static final Color BACKGROUND = new Color(250, 250, 250);
    private static final Color BORDER = new Color(150, 150, 150);
    private static final Color SELECTED = new Color(30, 90, 200);
    private static final Color HIGHLIGHTED = new Color(230, 140, 0);
    private static final Color EDGE = new Color(150, 150, 150);
    private static final Color EDGE_SELECTED = new Color(60, 60, 60);
    private static final Color CONFLICT = new Color(190, 0, 0);
    private static final Color TEXT = new Color(50, 50, 50);
    private static final Color MUTED = new Color(110, 110, 110);

    private final Callback callback;
    private final GraphLayout layout = new GraphLayout();
    private final List<Node> nodes = new ArrayList<>();
    private final Map<Entity, Node> nodeByEntity = new IdentityHashMap<>();
    private final List<Edge> edges = new ArrayList<>();
    private final Set<Node> selection = new LinkedHashSet<>();
    private Map<String, Color> typeColors = Collections.emptyMap();
    private Set<String> highlightedEvidence = Collections.emptySet();
    /** the entities matching the search, null without search */
    private Set<Entity> matches = null;
    private boolean badgesShown = true;
    private boolean layered = false, layeredDown = true;

    private double scale = 1, offsetX = 0, offsetY = 0;
    /** The transform of the graphics being painted, before panning and zooming. */
    private AffineTransform base = new AffineTransform();
    /** Until the user moves the view: keep everything in view. */
    private boolean autoFit = true;
    /** kept in the centre while the layout moves, until the user acts; null if none */
    private Node revealed = null;
    private final Timer timer = new Timer(15, e -> animate());
    /** when the last paint ended and how long it took, in nanoseconds */
    private long paintedAt = 0, paintTook = 0;
    private int step = 0, steps = 0;
    private double startTemperature = 0;

    private Node dragNode = null;
    private Point last = null;
    private boolean panning = false, dragged = false;



    GraphCanvas(final Callback callback) {
        this.callback = callback;
        setFont(javax.swing.UIManager.getFont("Label.font"));
        setOpaque(true);
        setBackground(BACKGROUND);
        setFocusable(true);
        setPreferredSize(new Dimension(600, 400));
        ToolTipManager.sharedInstance().registerComponent(this);

        final MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(final MouseEvent e) {
                onPressed(e);
            }
            @Override
            public void mouseDragged(final MouseEvent e) {
                onDragged(e);
            }
            @Override
            public void mouseReleased(final MouseEvent e) {
                onReleased(e);
            }
            @Override
            public void mouseClicked(final MouseEvent e) {
                if(e.getClickCount()==2 && SwingUtilities.isLeftMouseButton(e)) {
                    final Node node = nodeAt(e.getPoint());
                    if(node != null) {
                        callback.activated(node.entity, e.getX(), e.getY());
                    }
                }
            }
            @Override
            public void mouseWheelMoved(final MouseWheelEvent e) {
                autoFit = false;
                zoomAt(e.getPoint(), Math.pow(1.15, -e.getPreciseWheelRotation()));
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(final ComponentEvent e) {
                if(layered) { //the other direction may fit better now
                    placeInLayers();
                }
                if(autoFit) {
                    fit();
                }
            }
        });
    }



    /**
     * @return a header colour for each object type of the schema, the
     *         other types get one by {@link #typeColor}
     */
    static Map<String, Color> typeColors(final Schema schema) {
        final Map<String, Color> colors = new HashMap<>();
        final List<Type> types = schema.getObjectTypes();
        for(int i=0; i<types.size(); ++i) {
            colors.put(types.get(i).getName(), Color.getHSBColor(
                    (float)((0.58 + i * 0.618034) % 1.0), 0.28f, 0.97f));
        }
        return colors;
    }

    /** @return the type's colour, by its name if the schema hasn't got it */
    private Color typeColor(final String type) {
        final Color color = typeColors.get(type);
        if(color != null) {
            return color;
        }
        final float hue = (type.hashCode() & 0xFFFF) / 65536f;
        return Color.getHSBColor(hue, 0.18f, 0.93f);
    }

    /** @param shown whether boxes show how many evidence they merge */
    void setBadgesShown(final boolean shown) {
        badgesShown = shown;
    }

    /**
     * @param layered whether to lay boxes out in layers instead of by forces,
     *        each box after the ones referencing it: no crossings in small,
     *        tree-like graphs, and nothing moves while values change
     */
    void setLayered(final boolean layered) {
        this.layered = layered;
    }

    private Font titleFont() {
        return getFont().deriveFont(Font.BOLD);
    }

    private Font valueFont() {
        return getFont();
    }

    private Font labelFont() {
        return getFont().deriveFont(getFont().getSize2D() - 1);
    }

    private static String shorten(final String s) {
        return s.length()<=MAX_VALUE_LENGTH ? s : s.substring(0, MAX_VALUE_LENGTH-1) + "…";
    }

    private void measure(final Node node) {
        final Entity entity = node.entity;
        final List<String> attributes = entity.getAttributes();
        for(int f=0; f<attributes.size(); ++f) {
            final List<StatedValue> values = entity.getValues(f);
            if(!values.isEmpty()) {
                final StringJoiner joiner = new StringJoiner(" | ");
                for(final StatedValue value : values) {
                    joiner.add(shorten(value.toString()));
                }
                node.lines.add(attributes.get(f) + ": " + joiner);
                node.conflicts.add(values.size() > 1);
            }
        }
        node.badge = badgesShown ? "×" + entity.getEvidence().size() : "";

        final FontMetrics title = getFontMetrics(titleFont());
        final FontMetrics value = getFontMetrics(valueFont());
        int width = title.stringWidth(entity.getType())
                + value.stringWidth(node.badge) + 24;
        for(final String line : node.lines) {
            width = Math.max(width, value.stringWidth(line) + 14);
        }
        node.width = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, width));
        node.height = title.getHeight() + 8
                + (node.lines.isEmpty() ? 0 : node.lines.size() * value.getHeight() + 6);
    }



    /**
     * Shows a new graph, keeping positions: an entity takes the average
     * position of its members' previous entities, new ones are put next to
     * their neighbours.
     */
    void setGraph(final KnowledgeGraph graph, final Map<String, Color> typeColors) {
        this.typeColors = typeColors;
        final Map<InstanceKey, double[]> previous = new HashMap<>();
        final Set<InstanceKey> selectedKeys = new HashSet<>();
        for(final Node node : nodes) {
            for(final Member member : node.entity.getMembers()) {
                previous.put(member.getKey(), new double[]{node.x, node.y, node.pinned ? 1 : 0});
                if(selection.contains(node)) {
                    selectedKeys.add(member.getKey());
                }
            }
        }

        revealed = null;
        nodes.clear();
        nodeByEntity.clear();
        edges.clear();
        selection.clear();
        final List<Node> unplaced = new ArrayList<>();
        for(final Entity entity : graph.getEntities()) {
            final Node node = new Node(entity);
            double sx = 0, sy = 0;
            int count = 0;
            boolean pinned = false, selected = false;
            for(final Member member : entity.getMembers()) {
                final double[] p = previous.get(member.getKey());
                if(p != null) {
                    sx += p[0];
                    sy += p[1];
                    ++count;
                    pinned |= p[2] > 0;
                }
                selected |= selectedKeys.contains(member.getKey());
            }
            if(count > 0) {
                node.x = sx / count;
                node.y = sy / count;
                node.pinned = pinned;
            } else {
                unplaced.add(node);
            }
            measure(node);
            nodes.add(node);
            nodeByEntity.put(entity, node);
            if(selected) {
                selection.add(node);
            }
        }

        for(final Node node : nodes) {
            final List<String> attributes = node.entity.getAttributes();
            final Map<Node, StringJoiner> labels = new LinkedHashMap<>();
            final Set<Node> conflicting = new HashSet<>();
            for(int f=0; f<attributes.size(); ++f) {
                final List<Entity> targets = node.entity.getReferences(f);
                for(final Entity target : targets) {
                    final Node to = nodeByEntity.get(target);
                    labels.computeIfAbsent(to, k -> new StringJoiner(", ")).add(attributes.get(f));
                    if(targets.size() > 1) {
                        conflicting.add(to);
                    }
                }
            }
            for(final Map.Entry<Node, StringJoiner> entry : labels.entrySet()) {
                edges.add(new Edge(node, entry.getKey(), entry.getValue().toString(),
                        conflicting.contains(entry.getKey())));
            }
        }

        place(unplaced, previous.isEmpty());
        startLayout(unplaced.isEmpty() ? 60 : 300, unplaced.isEmpty() ? 12 : 60);
        if(autoFit) { //the first paint already: thousands of boxes zoomed in take long
            fitView();
        }
        repaint();
    }

    /** Gaps between layered boxes, room for the reference labels. */
    private static final double ROWS_GAP = 46, COLUMNS_GAP = 76, ROW_GAP = 26;

    /**
     * Places the unpinned nodes in layers, every node after the nodes
     * referencing it, in the direction that fits the view better.
     */
    private void placeInLayers() {
        final List<List<Node>> layers = layers();
        final double width = getWidth()>0 ? getWidth() : getPreferredSize().width;
        final double height = getHeight()>0 ? getHeight() : getPreferredSize().height;
        final double down = fitScale(placeInLayers(layers, true), width, height);
        final double right = fitScale(placeInLayers(layers, false), width, height);
        //hysteresis: don't flip while typing changes the widths a little
        layeredDown = layeredDown ? down >= right * 0.85 : down > right * 1.15;
        placeInLayers(layers, layeredDown);
    }

    private static double fitScale(final double[] size, final double width, final double height) {
        return Math.min(width / Math.max(1, size[0]), height / Math.max(1, size[1]));
    }

    /** @return the nodes by depth: longest reference path from a node nobody references */
    private List<List<Node>> layers() {
        final Map<Node, Integer> depth = new HashMap<>();
        for(final Node node : nodes) {
            depth.put(node, 0);
        }
        for(int round=0; round<nodes.size(); ++round) { //longest path, bounded for cycles
            boolean changed = false;
            for(final Edge edge : edges) {
                if(edge.from!=edge.to && depth.get(edge.to) < depth.get(edge.from) + 1) {
                    depth.put(edge.to, depth.get(edge.from) + 1);
                    changed = true;
                }
            }
            if(!changed) {
                break;
            }
        }
        final Map<Integer, List<Node>> layers = new java.util.TreeMap<>();
        for(final Node node : nodes) { //in object order
            layers.computeIfAbsent(depth.get(node), d -> new ArrayList<>()).add(node);
        }
        return new ArrayList<>(layers.values());
    }

    /**
     * @param down whether the layers are rows from top to bottom, else
     *        columns from left to right
     * @return width and height of the result
     */
    private double[] placeInLayers(final List<List<Node>> layers, final boolean down) {
        final Map<Node, Double> placed = new HashMap<>(); //position within the layer
        final double layerGap = down ? ROWS_GAP : COLUMNS_GAP; //labels are wide
        double layerStart = 0, extent = 0;
        for(final List<Node> layer : layers) {
            //next to their referrers, else in object order
            final Map<Node, Double> key = new HashMap<>();
            for(int i=0; i<layer.size(); ++i) {
                double sum = 0;
                int count = 0;
                for(final Edge edge : edges) {
                    if(edge.to==layer.get(i) && placed.containsKey(edge.from)) {
                        sum += placed.get(edge.from);
                        ++count;
                    }
                }
                key.put(layer.get(i), count>0 ? sum/count : i * 1e-6);
            }
            final List<Node> row = new ArrayList<>(layer);
            row.sort((a, b) -> Double.compare(key.get(a), key.get(b)));

            double length = -ROW_GAP, thickness = 0;
            for(final Node node : row) {
                length += (down ? node.width : node.height) + ROW_GAP;
                thickness = Math.max(thickness, down ? node.height : node.width);
            }
            double along = -length / 2;
            for(final Node node : row) {
                final double size = down ? node.width : node.height;
                final double position = along + size/2, across = layerStart + thickness/2;
                if(!node.pinned) {
                    node.x = down ? position : across;
                    node.y = down ? across : position;
                }
                placed.put(node, down ? node.x : node.y);
                along += size + ROW_GAP;
            }
            extent = Math.max(extent, length);
            layerStart += thickness + layerGap;
        }
        final double depth = layerStart - layerGap;
        return down ? new double[]{extent, depth} : new double[]{depth, extent};
    }

    /**
     * Puts new nodes next to their placed neighbours, one after the other;
     * nodes without any on a spiral around the centre.
     */
    private void place(final List<Node> unplaced, final boolean fresh) {
        final Set<Node> open = Collections.newSetFromMap(new IdentityHashMap<>());
        open.addAll(unplaced);
        double cx = 0, cy = 0;
        int placed = 0;
        for(final Node node : nodes) {
            if(!open.contains(node)) {
                cx += node.x;
                cy += node.y;
                ++placed;
            }
        }
        if(placed > 0) {
            cx /= placed;
            cy /= placed;
        }

        final Map<Node, List<Node>> neighbours = new IdentityHashMap<>();
        for(final Edge edge : edges) {
            if(edge.from != edge.to) {
                neighbours.computeIfAbsent(edge.from, k -> new ArrayList<>()).add(edge.to);
                neighbours.computeIfAbsent(edge.to, k -> new ArrayList<>()).add(edge.from);
            }
        }
        final ArrayDeque<Node> ready = new ArrayDeque<>(); //open, with a placed neighbour
        for(final Node node : unplaced) {
            for(final Node other : neighbours.getOrDefault(node, Collections.emptyList())) {
                if(!open.contains(other)) {
                    ready.add(node);
                    break;
                }
            }
        }
        int spiral = 0, next = 0;
        while(!open.isEmpty()) {
            Node node = ready.poll();
            if(node == null) { //unconnected so far: on a spiral around the centre
                while(!open.contains(unplaced.get(next))) {
                    ++next;
                }
                node = unplaced.get(next);
                final double angle = 2.399963 * spiral;
                final double radius = (fresh ? 90 : 300) * Math.sqrt(++spiral);
                node.x = cx + Math.cos(angle) * radius;
                node.y = cy + Math.sin(angle) * radius;
            } else if(open.contains(node)) {
                double sx = 0, sy = 0;
                int count = 0;
                for(final Node other : neighbours.get(node)) {
                    if(!open.contains(other)) {
                        sx += other.x;
                        sy += other.y;
                        ++count;
                    }
                }
                final double angle = 2.399963 * (spiral++);
                node.x = sx/count + Math.cos(angle) * 160;
                node.y = sy/count + Math.sin(angle) * 110;
            } else {
                continue; //placed meanwhile
            }
            open.remove(node);
            for(final Node other : neighbours.getOrDefault(node, Collections.emptyList())) {
                if(open.contains(other)) {
                    ready.add(other);
                }
            }
        }
    }



    private void startLayout(final int steps, final double temperature) {
        if(layered) { //no forces: boxes stay put while values are typed
            timer.stop();
            placeInLayers();
            if(autoFit) {
                fit();
            }
            repaint();
            return;
        }
        this.steps = steps;
        this.step = 0;
        this.startTemperature = temperature;
        timer.start();
    }

    /** Up to three steps per frame, fewer if they take long: the user may act meanwhile. */
    private void animate() {
        final long start = System.nanoTime();
        for(int i=0; i<3 && step<steps && System.nanoTime()-start < 15_000_000; ++i, ++step) {
            final double temperature = startTemperature * (1 - (double)step/steps) + 0.5;
            layout.step(nodes, edges, temperature);
        }
        if(step >= steps) {
            timer.stop();
        }
        //painting thousands of boxes takes long: at most a third of the time
        if(step>=steps || System.nanoTime()-paintedAt >= 2*paintTook) {
            if(autoFit) {
                fitView();
            } else if(revealed != null) {
                centre(revealed);
            }
            repaint();
        }
    }

    /** Unpins everything and lays it out from scratch. */
    void relayout() {
        for(final Node node : nodes) {
            node.pinned = false;
        }
        autoFit = true;
        startLayout(400, 80);
    }

    void fit() {
        fitView();
        repaint();
    }

    /** Zooms and pans so everything is in view, without repainting. */
    private void fitView() {
        if(nodes.isEmpty() || getWidth()<=0 || getHeight()<=0) {
            return;
        }
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for(final Node node : nodes) {
            minX = Math.min(minX, node.x - node.width/2.0);
            minY = Math.min(minY, node.y - node.height/2.0);
            maxX = Math.max(maxX, node.x + node.width/2.0);
            maxY = Math.max(maxY, node.y + node.height/2.0);
        }
        final double margin = 24;
        scale = Math.max(MIN_SCALE, Math.min(1.25, Math.min(
                (getWidth() - 2*margin) / Math.max(1, maxX - minX),
                (getHeight() - 2*margin) / Math.max(1, maxY - minY))));
        offsetX = getWidth()/2.0 - (minX + maxX)/2.0 * scale;
        offsetY = getHeight()/2.0 - (minY + maxY)/2.0 * scale;
    }

    void fitAndKeep() {
        autoFit = true;
        fit();
    }

    private void centre(final Node node) {
        offsetX = getWidth()/2.0 - node.x * scale;
        offsetY = getHeight()/2.0 - node.y * scale;
    }

    private void zoomAt(final Point p, final double factor) {
        revealed = null;
        final double newScale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale * factor));
        final double f = newScale / scale;
        offsetX = p.x - (p.x - offsetX) * f;
        offsetY = p.y - (p.y - offsetY) * f;
        scale = newScale;
        repaint();
    }

    /** Selects the entity and moves it into the centre, zoomed in to read it. */
    void reveal(final Entity entity) {
        final Node node = nodeByEntity.get(entity);
        if(node == null) {
            return;
        }
        selection.clear();
        selection.add(node);
        autoFit = false;
        if(scale < READABLE_SCALE) {
            scale = 1;
        }
        centre(node);
        revealed = node;
        repaint();
        callback.selectionChanged();
    }



    /** Selects the entity alone, null for none, without telling the callback. */
    void setSelected(final Entity entity) {
        selection.clear();
        final Node node = entity!=null ? nodeByEntity.get(entity) : null;
        if(node != null) {
            selection.add(node);
        }
        repaint();
    }

    List<Entity> getSelectedEntities() {
        final List<Entity> result = new ArrayList<>();
        for(final Node node : selection) {
            result.add(node.entity);
        }
        return result;
    }

    void setHighlightedEvidence(final Set<String> evidenceIds) {
        highlightedEvidence = new HashSet<>(evidenceIds);
        repaint();
    }

    /**
     * @param matches the entities matching a search, the others are faded;
     *        null without search
     */
    void setMatches(final Set<Entity> matches) {
        if(matches == null) {
            this.matches = null;
        } else {
            this.matches = Collections.newSetFromMap(new IdentityHashMap<>());
            this.matches.addAll(matches);
        }
        repaint();
    }

    private boolean isFaded(final Node node) {
        return matches!=null && !matches.contains(node.entity);
    }

    private boolean isHighlighted(final Node node) {
        for(final String id : highlightedEvidence) {
            if(node.entity.contains(id)) {
                return true;
            }
        }
        return false;
    }

    private Node nodeAt(final Point p) {
        final double wx = (p.x - offsetX) / scale, wy = (p.y - offsetY) / scale;
        for(int i=nodes.size()-1; i>=0; --i) {
            if(nodes.get(i).contains(wx, wy)) {
                return nodes.get(i);
            }
        }
        return null;
    }



    private void onPressed(final MouseEvent e) {
        requestFocusInWindow();
        last = e.getPoint();
        dragged = false;
        revealed = null;
        final Node node = nodeAt(e.getPoint());
        if(e.isPopupTrigger()) {
            popup(e, node);
            return;
        }
        if(SwingUtilities.isLeftMouseButton(e)) {
            if(node != null) {
                if(e.isControlDown() || e.isShiftDown()) {
                    if(!selection.remove(node)) {
                        selection.add(node);
                    }
                } else if(!selection.contains(node)) {
                    selection.clear();
                    selection.add(node);
                }
                dragNode = selection.contains(node) ? node : null;
                callback.selectionChanged();
            } else {
                if(!e.isControlDown() && !selection.isEmpty()) {
                    selection.clear();
                    callback.selectionChanged();
                }
                panning = true;
            }
        } else if(SwingUtilities.isMiddleMouseButton(e)) {
            panning = true;
        }
        repaint();
    }

    private void onDragged(final MouseEvent e) {
        if(last == null) {
            return;
        }
        final int dx = e.getX() - last.x, dy = e.getY() - last.y;
        if(dragNode != null) {
            for(final Node node : selection) {
                node.x += dx / scale;
                node.y += dy / scale;
                node.pinned = true;
            }
            dragged = true;
        } else if(panning) {
            offsetX += dx;
            offsetY += dy;
            autoFit = false;
        }
        last = e.getPoint();
        repaint();
    }

    private void onReleased(final MouseEvent e) {
        if(e.isPopupTrigger()) {
            popup(e, nodeAt(e.getPoint()));
        }
        if(dragNode!=null && dragged) {
            layout.removeOverlaps(nodes);
            startLayout(40, 8); //make room around the dropped box
        } else if(dragNode!=null && selection.size()>1 && !e.isControlDown() && !e.isShiftDown()) {
            selection.clear(); //only clicked: this one alone
            selection.add(dragNode);
            callback.selectionChanged();
            repaint();
        }
        dragNode = null;
        panning = false;
        last = null;
    }

    private void popup(final MouseEvent e, final Node node) {
        if(node!=null && !selection.contains(node)) {
            selection.clear();
            selection.add(node);
            callback.selectionChanged();
            repaint();
        }
        callback.popup(e.getX(), e.getY());
    }



    @Override
    public String getToolTipText(final MouseEvent e) {
        final Node node = nodeAt(e.getPoint());
        if(node == null) {
            return null;
        }
        final StringBuilder html = new StringBuilder("<html><b>")
                .append(escape(node.entity.toString())).append("</b><br>");
        final List<Evidence> evidence = node.entity.getEvidence();
        html.append(GraphPanel.count(node.entity.getMembers().size(), "object", "objects")).append(" from ")
            .append(evidence.size()).append(" evidence:");
        int shown = 0;
        for(final Evidence ev : evidence) {
            if(++shown > 12) {
                html.append("<br>…");
                break;
            }
            html.append("<br>• ").append(escape(ev.toString()));
        }
        if(node.pinned) {
            html.append("<br><i>pinned, Re-layout frees it</i>");
        }
        return html.append("</html>").toString();
    }



    private static final BasicStroke EDGE_STROKE = new BasicStroke(1.2f);
    private static final BasicStroke EDGE_SELECTED_STROKE = new BasicStroke(1.8f);
    private static final BasicStroke BORDER_STROKE = new BasicStroke(1f);
    private static final BasicStroke MARKED_STROKE = new BasicStroke(2.5f);
    private static final Color LABEL_BACKGROUND = new Color(250, 250, 250, 220);
    /** More boxes in view are shown without text: it would take long and be a mess. */
    private static final int MAX_TEXT_BOXES = 400;

    /** What a paint uses: fonts at the zoom, their metrics and the visible part of the world. */
    private static final class Paint {
        final Font title, value, label;
        final FontMetrics titleMetrics, valueMetrics, zoomedValueMetrics, labelMetrics;
        /** whether text is big enough to read, among not too many boxes */
        boolean text;
        final double left, top, right, bottom;

        Paint(final GraphCanvas canvas, final Rectangle clip) {
            title = canvas.zoomed(canvas.titleFont());
            value = canvas.zoomed(canvas.valueFont());
            label = canvas.zoomed(canvas.labelFont());
            titleMetrics = canvas.getFontMetrics(canvas.titleFont());
            valueMetrics = canvas.getFontMetrics(canvas.valueFont());
            zoomedValueMetrics = canvas.getFontMetrics(value);
            labelMetrics = canvas.getFontMetrics(label);
            text = value.getSize2D() >= 4;
            left = (clip.x - canvas.offsetX) / canvas.scale;
            top = (clip.y - canvas.offsetY) / canvas.scale;
            right = (clip.x + clip.width - canvas.offsetX) / canvas.scale;
            bottom = (clip.y + clip.height - canvas.offsetY) / canvas.scale;
        }

        /** @return whether something around (x, y) reaching that far may be visible */
        boolean visible(final double x0, final double y0, final double x1, final double y1, final double margin) {
            return Math.max(x0, x1) + margin >= left && Math.min(x0, x1) - margin <= right
                && Math.max(y0, y1) + margin >= top && Math.min(y0, y1) - margin <= bottom;
        }
    }

    /**
     * Paints only what is in view, and text only when it is readable: a
     * graph of thousands of boxes zoomed out is mostly coloured boxes.
     */
    @Override
    protected void paintComponent(final Graphics g0) {
        final long start = System.nanoTime();
        final Graphics2D g = (Graphics2D)g0.create();
        try {
            g.setColor(getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            base = g.getTransform();

            if(nodes.isEmpty()) {
                return;
            }

            final Rectangle clip = g.getClipBounds()!=null ? g.getClipBounds()
                    : new Rectangle(0, 0, getWidth(), getHeight());
            final Paint paint = new Paint(this, clip);
            final List<Node> visible = new ArrayList<>();
            for(final Node node : nodes) {
                if(paint.visible(node.x, node.y, node.x, node.y, Math.max(node.width, node.height))) {
                    visible.add(node);
                }
            }
            paint.text &= visible.size() <= MAX_TEXT_BOXES;
            if(!paint.text) { //specks: smoothing them costs much and shows little
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            }
            g.translate(offsetX, offsetY);
            g.scale(scale, scale);
            //searching: what doesn't match faded, below what does
            final Composite opaque = g.getComposite();
            for(final boolean faded : matches!=null ? new boolean[]{true, false} : new boolean[]{false}) {
                g.setComposite(faded ? FADED : opaque);
                for(final Edge edge : edges) {
                    if((isFaded(edge.from) || isFaded(edge.to)) == faded
                            && paint.visible(edge.from.x, edge.from.y, edge.to.x, edge.to.y,
                                             Math.max(edge.from.width, edge.to.width))) {
                        paintEdge(g, edge, paint);
                    }
                }
                for(final Node node : visible) {
                    if(isFaded(node) == faded) {
                        paintNode(g, node, paint);
                    }
                }
            }
        } finally {
            g.dispose();
            paintedAt = System.nanoTime();
            paintTook = paintedAt - start;
        }
    }

    /** Where the line from the centre towards (dx, dy) leaves the box. */
    private static double[] border(final Node node, final double dx, final double dy, final double margin) {
        final double hw = node.width/2.0 + margin, hh = node.height/2.0 + margin;
        final double t = Math.min(dx!=0 ? hw/Math.abs(dx) : Double.MAX_VALUE,
                                  dy!=0 ? hh/Math.abs(dy) : Double.MAX_VALUE);
        return new double[]{node.x + dx*t, node.y + dy*t};
    }

    private void paintEdge(final Graphics2D g, final Edge edge, final Paint paint) {
        final boolean selected = selection.contains(edge.from) || selection.contains(edge.to);
        final Color color = edge.conflict ? CONFLICT : selected ? EDGE_SELECTED : EDGE;
        g.setColor(color);
        g.setStroke(selected ? EDGE_SELECTED_STROKE : EDGE_STROKE);

        final double lx, ly;
        if(edge.from == edge.to) { //self reference: a loop on the corner
            final Node n = edge.from;
            final double x = n.x + n.width/2.0 - 14, y = n.y - n.height/2.0;
            g.draw(new java.awt.geom.Ellipse2D.Double(x - 4, y - 22, 26, 26));
            lx = x + 24;
            ly = y - 18;
        } else {
            final double dx = edge.to.x - edge.from.x, dy = edge.to.y - edge.from.y;
            if(Math.abs(dx) < 0.01 && Math.abs(dy) < 0.01) {
                return;
            }
            final double[] a = border(edge.from, dx, dy, 0);
            final double[] b = border(edge.to, -dx, -dy, 2);
            final Path2D.Double line = new Path2D.Double();
            line.moveTo(a[0], a[1]);
            line.lineTo(b[0], b[1]);
            g.draw(line);
            if(!paint.text) {
                return; //arrow head and label would be specks
            }

            //arrow head
            final double angle = Math.atan2(b[1] - a[1], b[0] - a[0]);
            final double size = 9;
            final Path2D.Double head = new Path2D.Double();
            head.moveTo(b[0], b[1]);
            head.lineTo(b[0] - size*Math.cos(angle - 0.4), b[1] - size*Math.sin(angle - 0.4));
            head.lineTo(b[0] - size*Math.cos(angle + 0.4), b[1] - size*Math.sin(angle + 0.4));
            head.closePath();
            g.fill(head);
            lx = (a[0] + b[0]) / 2;
            ly = (a[1] + b[1]) / 2;
        }
        if(!paint.text) {
            return;
        }

        //label on a light background, sized in world units
        final double w = paint.labelMetrics.stringWidth(edge.label) / scale;
        final double h = paint.labelMetrics.getHeight() / scale;
        final double x = lx - w/2.0, y = ly - h/2.0;
        g.setColor(LABEL_BACKGROUND);
        g.fill(new RoundRectangle2D.Double(x - 3, y, w + 6, h, 6, 6));
        g.setColor(edge.conflict ? CONFLICT : MUTED);
        drawText(g, edge.label, paint.label, paint.labelMetrics, x, y + paint.labelMetrics.getAscent() / scale, false);
    }

    /**
     * @return the font at the zoom, its size rounded to half pixels: each
     *         new size renders all glyphs anew, while the view fits a moving
     *         layout the zoom changes every frame
     */
    private Font zoomed(final Font font) {
        return font.deriveFont(Math.round(font.getSize2D() * scale * 2) / 2f);
    }

    /**
     * Draws text at a world position, but untransformed with a font scaled to
     * the zoom: glyphs scaled after hinting would be snapped to whole pixels
     * one by one and get uneven gaps.
     *
     * @param zoomed the font scaled to the zoom, with its metrics
     * @param right whether x is the right end of the text instead of the left
     */
    private void drawText(final Graphics2D g, final String text, final Font zoomed, final FontMetrics metrics,
            final double x, final double y, final boolean right) {
        final AffineTransform world = g.getTransform();
        double px = offsetX + x * scale;
        if(right) {
            px -= metrics.stringWidth(text);
        }
        g.setTransform(base);
        g.setFont(zoomed);
        g.drawString(text, (float)px, (float)(offsetY + y * scale));
        g.setTransform(world);
    }

    private void paintNode(final Graphics2D g, final Node node, final Paint paint) {
        final double x = node.x - node.width/2.0, y = node.y - node.height/2.0;
        final int header = paint.titleMetrics.getHeight() + 6;
        final Shape box;
        if(paint.text) {
            box = new RoundRectangle2D.Double(x, y, node.width, node.height, 10, 10);
            g.setColor(Color.WHITE);
            g.fill(box);
            final Shape clip = g.getClip();
            g.clip(box);
            g.setColor(typeColor(node.entity.getType()));
            g.fillRect((int)Math.floor(x), (int)Math.floor(y), node.width + 1, header);
            g.setClip(clip);
        } else { //a coloured speck
            box = new Rectangle2D.Double(x, y, node.width, node.height);
            g.setColor(typeColor(node.entity.getType()));
            g.fill(box);
        }

        if(paint.text) {
            final FontMetrics zoomedTitle = getFontMetrics(paint.title);
            final double titleY = y + 3 + paint.titleMetrics.getAscent();
            g.setColor(node.entity.hasConflict() ? CONFLICT : Color.BLACK);
            drawText(g, node.entity.getType(), paint.title, zoomedTitle, x + 7, titleY, false);
            g.setColor(MUTED);
            drawText(g, node.badge, paint.value, paint.zoomedValueMetrics, x + node.width - 7, titleY, true);

            final double available = (node.width - 12) * scale;
            double ly = y + header + 3 + paint.valueMetrics.getAscent();
            for(int i=0; i<node.lines.size(); ++i) {
                g.setColor(node.conflicts.get(i) ? CONFLICT : TEXT);
                final String line = node.lines.get(i);
                String shown = line;
                while(shown.length()>1 && paint.zoomedValueMetrics.stringWidth(shown) > available) {
                    shown = shown.substring(0, shown.length()-2) + "…";
                }
                drawText(g, shown, paint.value, paint.zoomedValueMetrics, x + 7, ly, false);
                ly += paint.valueMetrics.getHeight();
            }
        }

        if(selection.contains(node)) {
            g.setColor(SELECTED);
            g.setStroke(MARKED_STROKE);
        } else if(isHighlighted(node)) {
            g.setColor(HIGHLIGHTED);
            g.setStroke(MARKED_STROKE);
        } else {
            g.setColor(BORDER);
            g.setStroke(BORDER_STROKE);
        }
        g.draw(box);
        if(node.pinned) {
            g.setColor(MUTED);
            g.fill(new java.awt.geom.Ellipse2D.Double(x + node.width - 5, y - 3, 7, 7));
        }
    }
}