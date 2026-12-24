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
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;



/**
 * Tool for a {@link LayeredImagePanel}: while active, dragging with the left
 * mouse button selects a rectangle of whole image pixels. On release, the
 * listener gets it; the selection is shown until the listener returns (e.g.
 * while it shows a modal dialog for the region).
 *
 * <p>The middle button still pans, the wheel still zooms. Escape cancels a
 * drag. Drags shorter than {@link #MIN_DRAG} screen pixels count as clicks
 * and select nothing.</p>
 */
public class RectangleSelector {

    /** Screen pixels the mouse has to move for a selection (else it's a click). */
    public static final int MIN_DRAG = 4;

    /** Shades what is selected. */
    static final Color FILL_COLOR = new Color(0, 120, 255, 40);

    private final LayeredImagePanel viewer;
    private final Consumer<Rectangle> listener;
    private final SelectionLayer layer = new SelectionLayer();

    private boolean active = false;
    /** Where the drag started, in view coordinates; {@code null} if not dragging. */
    private Point dragStart;
    /** The image pixel where the drag started. */
    private Point anchor;
    /** The current selection, {@code null} if none. */
    private Rectangle selection;



    /**
     * @param listener Gets the selected region (in image pixels, within the
     *        image, at least 1 &times; 1), on the event dispatch thread.
     */
    public RectangleSelector(final LayeredImagePanel viewer, final Consumer<Rectangle> listener) {
        this.viewer = Objects.requireNonNull(viewer);
        this.listener = Objects.requireNonNull(listener);

        final MouseHandler mouseHandler = new MouseHandler();
        viewer.getView().addMouseListener(mouseHandler);
        viewer.getView().addMouseMotionListener(mouseHandler);
        viewer.getView().addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(final KeyEvent e) {
                if(e.getKeyCode() == KeyEvent.VK_ESCAPE && dragStart != null) {
                    cancel();
                    e.consume();
                }
            }
        });
    }



    /** @param active If left drags select (instead of panning). */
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

    private void cancel() {
        dragStart = null;
        anchor = null;
        setSelection(null);
    }

    private void setSelection(final Rectangle selection) {
        this.selection = selection;
        if(selection != null && !viewer.getLayers().contains(layer) && viewer.getImage() != null) {
            viewer.addOverlay(layer);
        } else if(selection == null) {
            viewer.removeOverlay(layer);
        }
        layer.contentChanged();
    }

    /** @return The image pixel at the view point, clamped into the image. */
    private Point clampedPixel(final Point viewPoint) {
        final Point2D p = viewer.viewToImage(viewPoint);
        final int width = viewer.getImage().getWidth();
        final int height = viewer.getImage().getHeight();
        return new Point(
                (int)Math.max(0, Math.min(width - 1, Math.floor(p.getX()))),
                (int)Math.max(0, Math.min(height - 1, Math.floor(p.getY()))));
    }



    private final class MouseHandler extends MouseAdapter {

        @Override
        public void mousePressed(final MouseEvent e) {
            if(active && SwingUtilities.isLeftMouseButton(e) && viewer.getImage() != null) {
                dragStart = e.getPoint();
                anchor = clampedPixel(e.getPoint());
            }
        }

        @Override
        public void mouseDragged(final MouseEvent e) {
            if(dragStart == null) {
                return;
            }
            if(selection == null && dragStart.distance(e.getPoint()) < MIN_DRAG) {
                return;
            }
            final Point p = clampedPixel(e.getPoint());
            // Both corner pixels included
            setSelection(new Rectangle(
                    Math.min(anchor.x, p.x), Math.min(anchor.y, p.y),
                    Math.abs(p.x - anchor.x) + 1, Math.abs(p.y - anchor.y) + 1));
        }

        @Override
        public void mouseReleased(final MouseEvent e) {
            if(dragStart == null || !SwingUtilities.isLeftMouseButton(e)) {
                return;
            }
            final Rectangle selected = selection;
            dragStart = null;
            anchor = null;
            if(selected != null) {
                try {
                    // Still shown, e.g. behind a modal dialog for the region
                    listener.accept(new Rectangle(selected));
                } finally {
                    setSelection(null);
                }
            }
        }
    }



    /** Outline (dashed, constant width on screen) and a light fill. */
    private final class SelectionLayer extends Layer {

        SelectionLayer() {
            super("Selection", null);
        }

        @Override
        protected boolean hasToggleButton() {
            return false;
        }

        @Override
        protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
            final Rectangle r = selection;
            if(r == null) {
                return;
            }
            final Rectangle2D shape = new Rectangle2D.Double(r.x, r.y, r.width, r.height);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.setColor(FILL_COLOR);
            g.fill(shape);
            drawOutline(g, shape, zoom);
        }
    }
}
