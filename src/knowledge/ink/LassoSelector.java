package knowledge.ink;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import javax.swing.SwingUtilities;



/**
 * Tool for a {@link LayeredImagePanel}: while active, dragging draws a
 * freehand outline, which closes itself. On release, the listener gets it;
 * the outline is shown until the listener returns (e.g. while it shows a
 * modal dialog for the area). Escape cancels a drag.
 *
 * <p>The middle button still pans, the wheel still zooms.</p>
 */
public class LassoSelector {

    /** Screen pixels the mouse has to move for the next point of the outline. */
    public static final int POINT_DISTANCE = 3;

    private final LayeredImagePanel viewer;
    private final Color color;
    private final boolean outsideToo;
    private final BiConsumer<List<Point2D.Double>, Boolean> listener;
    private final OutlineLayer layer = new OutlineLayer();

    private boolean active = false;
    /** The outline shown, in image coordinates; {@code null} if none. */
    private List<Point2D.Double> points;
    /** If {@link #points} is being drawn, else it's with the listener. */
    private boolean drawing = false;
    /** If the inside is selected, else the outside. */
    private boolean inside;
    private Point lastViewPoint;



    /**
     * @param color Shades what is selected, translucent.
     * @param outsideToo If the right button draws outlines too, selecting
     *        what is outside.
     * @param listener Gets the outline (at least 3 points in image
     *        coordinates, closed implicitly) and if its inside is selected,
     *        on the event dispatch thread.
     */
    public LassoSelector(final LayeredImagePanel viewer, final Color color, final boolean outsideToo,
            final BiConsumer<List<Point2D.Double>, Boolean> listener) {
        this.viewer = Objects.requireNonNull(viewer);
        this.color = Objects.requireNonNull(color);
        this.outsideToo = outsideToo;
        this.listener = Objects.requireNonNull(listener);

        final MouseHandler mouseHandler = new MouseHandler();
        viewer.getView().addMouseListener(mouseHandler);
        viewer.getView().addMouseMotionListener(mouseHandler);
        viewer.getView().addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(final KeyEvent e) {
                if(e.getKeyCode() == KeyEvent.VK_ESCAPE && drawing) {
                    cancel();
                    e.consume();
                }
            }
        });
    }



    /** @param active If drags outline (instead of left drags panning). */
    public void setActive(final boolean active) {
        if(this.active == active) {
            return;
        }
        this.active = active;
        if(!active) {
            cancel();
        }
        viewer.setLeftDragPans(!active);
        viewer.getView().setCursor(active ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : null);
    }

    /** @return If an outline is being drawn. */
    public boolean isDrawing() {
        return drawing;
    }

    private void cancel() {
        drawing = false;
        points = null;
        viewer.removeOverlay(layer);
    }

    /**
     * Rasterizes an outline: the pixels whose centers lie inside (even-odd
     * rule, so a self-crossing outline leaves its loops out).
     *
     * @param outline In image coordinates, closed implicitly.
     */
    public static Bitmap mask(final List<Point2D.Double> outline, final int width, final int height) {
        final Bitmap mask = new Bitmap(width, height);
        final int n = outline.size();
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for(final Point2D.Double p : outline) {
            minY = Math.min(minY, p.y);
            maxY = Math.max(maxY, p.y);
        }
        final double[] crossings = new double[n];
        final int y0 = (int)Math.max(0, Math.floor(minY));
        final int y1 = (int)Math.min(height - 1, Math.ceil(maxY));
        for(int y=y0; y<=y1; y++) {
            final double cy = y + 0.5;
            int count = 0;
            for(int i=0; i<n; i++) {
                final Point2D.Double a = outline.get(i);
                final Point2D.Double b = outline.get((i + 1) % n);
                if((a.y <= cy) != (b.y <= cy)) {
                    crossings[count++] = a.x + (cy - a.y) * (b.x - a.x) / (b.y - a.y);
                }
            }
            Arrays.sort(crossings, 0, count);
            for(int i=0; i+1<count; i+=2) {
                // Pixels whose centers lie in [from, to)
                final int x0 = (int)Math.max(0, Math.ceil(crossings[i] - 0.5));
                final int x1 = (int)Math.min(width - 1, Math.ceil(crossings[i + 1] - 0.5) - 1);
                if(x0 <= x1) {
                    mask.setSpan(y, x0, x1, true);
                }
            }
        }
        return mask;
    }



    private final class MouseHandler extends MouseAdapter {

        @Override
        public void mousePressed(final MouseEvent e) {
            final boolean left = SwingUtilities.isLeftMouseButton(e);
            if(!active || points != null || viewer.getImage() == null
                    || !left && !(outsideToo && SwingUtilities.isRightMouseButton(e))) {
                return;
            }
            drawing = true;
            inside = left;
            points = new ArrayList<>();
            lastViewPoint = e.getPoint();
            points.add(viewer.viewToImage(e.getPoint()));
            viewer.addOverlay(layer);
        }

        @Override
        public void mouseDragged(final MouseEvent e) {
            if(drawing && e.getPoint().distance(lastViewPoint) >= POINT_DISTANCE) {
                lastViewPoint = e.getPoint();
                points.add(viewer.viewToImage(e.getPoint()));
                layer.contentChanged();
            }
        }

        @Override
        public void mouseReleased(final MouseEvent e) {
            if(!drawing || SwingUtilities.isLeftMouseButton(e) != inside) {
                return;
            }
            drawing = false;
            try {
                if(points.size() >= 3) {
                    // Still shown, e.g. behind a modal dialog for the area
                    listener.accept(points, inside);
                }
            } finally {
                cancel();
            }
        }
    }



    /** The outline: what is selected shaded, the line white under black dashes. */
    private final class OutlineLayer extends Layer {

        OutlineLayer() {
            super("Lasso", null);
        }

        @Override
        protected boolean hasToggleButton() {
            return false;
        }

        @Override
        protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
            final List<Point2D.Double> p = points;
            if(p == null) {
                return;
            }
            final Path2D.Double path = new Path2D.Double(Path2D.WIND_EVEN_ODD);
            path.moveTo(p.get(0).x, p.get(0).y);
            for(int i=1; i<p.size(); i++) {
                path.lineTo(p.get(i).x, p.get(i).y);
            }
            path.closePath();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);
            if(inside) {
                g.fill(path);
            } else {
                final Path2D.Double outside = new Path2D.Double(Path2D.WIND_EVEN_ODD);
                outside.append(new Rectangle(viewer.getImage().getWidth(), viewer.getImage().getHeight()), false);
                outside.append(path, false);
                g.fill(outside);
            }
            drawOutline(g, path, zoom);
        }
    }
}
