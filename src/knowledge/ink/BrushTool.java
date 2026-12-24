package knowledge.ink;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.util.Objects;
import javax.swing.SwingUtilities;



/**
 * Round pen & eraser for a {@link Bitmap} shown in a {@link LayeredImagePanel}:
 * while active, dragging with the left mouse button draws (pen) or erases
 * (eraser); the right button does the opposite. The middle button still
 * pans, the wheel still zooms.
 *
 * <p>The diameter is in image pixels. The brush snaps to the pixel grid
 * (odd diameters to pixel centers, even ones to pixel corners), so the same
 * diameter always paints the same shape, and a stroke is interpolated so
 * fast moves leave no gaps. An outline shows where it would paint.</p>
 *
 * <p>Shift + click paints a straight line from where the last stroke ended,
 * e.g. to repair a broken stroke (shown dashed while Shift is held).</p>
 */
public class BrushTool {

    public enum Mode {
        PEN, ERASER
    }

    public static final int MIN_DIAMETER = 1;
    public static final int MAX_DIAMETER = 256;
    public static final int DEFAULT_DIAMETER = 5;

    private final LayeredImagePanel viewer;
    private final Bitmap bitmap;
    private final Layer bitmapLayer;
    /** Makes every stroke one undoable edit. */
    private final BitmapRecorder recorder;
    private final OutlineLayer outline = new OutlineLayer();

    /** {@code null} if inactive. */
    private Mode mode = null;
    private int diameter = DEFAULT_DIAMETER;
    /** While stroking: what is painted, and the last brush center (snapped). */
    private Boolean strokeValue;
    private Point2D.Double last;
    /** Where the brush would paint (snapped), {@code null} if the mouse is outside. */
    private Point2D.Double hover;
    /** Where the last stroke ended, {@code null} if none: Shift + click continues from there. */
    private Point2D.Double lastEnd;
    /** If Shift was held at the last mouse move: the straight line is shown. */
    private boolean shiftDown;



    /**
     * @param recorder Of the bitmap to paint: every stroke becomes one undoable edit.
     * @param bitmapLayer Shows the bitmap: signalled after every change.
     */
    public BrushTool(final LayeredImagePanel viewer, final BitmapRecorder recorder, final Layer bitmapLayer) {
        this.viewer = Objects.requireNonNull(viewer);
        this.recorder = Objects.requireNonNull(recorder);
        bitmap = recorder.getBitmap();
        this.bitmapLayer = Objects.requireNonNull(bitmapLayer);
        final MouseHandler mouseHandler = new MouseHandler();
        viewer.getView().addMouseListener(mouseHandler);
        viewer.getView().addMouseMotionListener(mouseHandler);
    }



    /** @return The mode, {@code null} if inactive. */
    public Mode getMode() {
        return mode;
    }

    /** @param mode {@code null} deactivates the tool (left drags pan again). */
    public void setMode(final Mode mode) {
        if(this.mode == mode) {
            return;
        }
        final boolean wasActive = this.mode != null;
        this.mode = mode;
        endStroke();
        if(mode != null && !wasActive) {
            viewer.setLeftDragPans(false);
            viewer.getView().setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
            if(!viewer.getLayers().contains(outline)) {
                viewer.addOverlay(outline);
            }
        } else if(mode == null) {
            viewer.setLeftDragPans(true);
            viewer.getView().setCursor(null);
            viewer.removeOverlay(outline);
            hover = null;
            lastEnd = null;
        }
        outline.contentChanged();
    }

    /** @return The diameter in image pixels. */
    public int getDiameter() {
        return diameter;
    }

    /** @param diameter In image pixels, clamped to [{@link #MIN_DIAMETER}, {@link #MAX_DIAMETER}]. */
    public void setDiameter(final int diameter) {
        this.diameter = Math.max(MIN_DIAMETER, Math.min(MAX_DIAMETER, diameter));
        if(hover != null) {
            // Re-snap: odd & even diameters snap differently
            hover = snap(hover.x, hover.y);
        }
        outline.contentChanged();
    }

    /** Snaps a brush center to the grid: odd diameters to pixel centers, even ones to corners. */
    private Point2D.Double snap(final double x, final double y) {
        return diameter % 2 == 1
                ? new Point2D.Double(Math.floor(x) + 0.5, Math.floor(y) + 0.5)
                : new Point2D.Double(Math.rint(x), Math.rint(y));
    }

    private Point2D.Double snapped(final Point viewPoint) {
        final Point2D.Double p = viewer.viewToImage(viewPoint);
        return snap(p.x, p.y);
    }

    private void stamp(final Point2D.Double center) {
        bitmap.fillCircle(center.x, center.y, diameter, strokeValue);
    }

    /** Paints from the last center to the new one, without gaps. */
    private void strokeTo(final Point2D.Double target) {
        // Steps short enough that consecutive stamps overlap or touch
        final double step = Math.max(0.5, diameter / 4.0);
        final double distance = last.distance(target);
        final int steps = (int)Math.min(1_000_000, Math.ceil(distance / step));
        Point2D.Double previous = last;
        for(int i=1; i<=steps; i++) {
            final Point2D.Double p = snap(last.x + (target.x - last.x) * i / steps,
                    last.y + (target.y - last.y) * i / steps);
            if(!p.equals(previous)) {
                stamp(p);
                previous = p;
            }
        }
        last = previous;
    }

    private void endStroke() {
        if(strokeValue != null && last != null) {
            lastEnd = last;
        }
        if(strokeValue != null && recorder.isRecording()) {
            recorder.end(strokeValue ? "Draw" : "Erase");
        }
        strokeValue = null;
        last = null;
    }

    /** @return If a stroke is being drawn (mouse button down). */
    public boolean isStroking() {
        return strokeValue != null;
    }

    private void setHover(final Point2D.Double hover) {
        this.hover = hover;
        outline.contentChanged();
    }



    private final class MouseHandler extends MouseAdapter {

        @Override
        public void mousePressed(final MouseEvent e) {
            if(mode == null || strokeValue != null || viewer.getImage() == null) {
                return;
            }
            final boolean left = SwingUtilities.isLeftMouseButton(e);
            if(!left && !SwingUtilities.isRightMouseButton(e)) {
                return;
            }
            // Left: the mode, right: the opposite
            if(recorder.isRecording()) {
                // Someone else is changing the bitmap
                return;
            }
            recorder.begin();
            strokeValue = (mode == Mode.PEN) == left;
            final Point2D.Double p = snapped(e.getPoint());
            if(e.isShiftDown() && lastEnd != null) {
                // Straight on from the last stroke
                last = snap(lastEnd.x, lastEnd.y);
                stamp(last);
                strokeTo(p);
            } else {
                last = p;
                stamp(last);
            }
            setHover(p);
            bitmapLayer.contentChanged();
        }

        @Override
        public void mouseDragged(final MouseEvent e) {
            if(mode == null) {
                return;
            }
            final Point2D.Double p = snapped(e.getPoint());
            if(strokeValue != null) {
                strokeTo(p);
                bitmapLayer.contentChanged();
            }
            setHover(p);
        }

        @Override
        public void mouseReleased(final MouseEvent e) {
            if(strokeValue != null && (SwingUtilities.isLeftMouseButton(e) || SwingUtilities.isRightMouseButton(e))) {
                endStroke();
            }
        }

        @Override
        public void mouseMoved(final MouseEvent e) {
            if(mode != null) {
                shiftDown = e.isShiftDown();
                setHover(snapped(e.getPoint()));
            }
        }

        @Override
        public void mouseExited(final MouseEvent e) {
            if(mode != null && strokeValue == null) {
                setHover(null);
            }
        }
    }



    /** The brush's circle at the mouse, one screen pixel wide, white under black dashes. */
    private final class OutlineLayer extends Layer {

        OutlineLayer() {
            super("Brush", null);
        }

        @Override
        protected boolean hasToggleButton() {
            return false;
        }

        @Override
        protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
            final Point2D.Double center = hover;
            if(center == null || mode == null) {
                return;
            }
            // At least a few screen pixels, so small brushes stay visible when zoomed out
            final double radius = Math.max(diameter / 2.0, 3 / zoom);
            final Ellipse2D.Double circle = new Ellipse2D.Double(
                    center.x - radius, center.y - radius, 2 * radius, 2 * radius);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            final float pixel = (float)(1 / zoom);
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(pixel));
            g.draw(circle);
            g.setColor(mode == Mode.PEN ? Color.BLACK : new Color(0x0060FF));
            g.setStroke(new BasicStroke(pixel, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                    10, new float[] {3 * pixel, 3 * pixel}, 0));
            g.draw(circle);
            final Point2D.Double from = lastEnd;
            if(shiftDown && from != null && strokeValue == null) {
                // The straight line Shift + click would paint
                final java.awt.geom.Line2D.Double line = new java.awt.geom.Line2D.Double(from, center);
                g.setStroke(new BasicStroke(Math.max(pixel, diameter), BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND));
                g.setColor(new Color(mode == Mode.PEN ? 0x40000000 : 0x400060FF, true));
                g.draw(line);
            }
        }
    }
}
