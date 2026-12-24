package knowledge.ink;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;



/**
 * Drag tool growing the ink by the image (magic wand), e.g. for faint
 * strokes the binarization missed: press on one, and the pixels connected
 * to it that are at most a tolerance lighter (anything darker too) are
 * shown; dragging right raises the tolerance, left lowers it; releasing adds
 * them to the ink. With the right button the pixels of the pressed shade
 * (&plusmn; tolerance) are erased from the ink instead, e.g. bleed-through.
 * Escape cancels.
 *
 * <p>Only the visible part of the image is grown into: zoom to where you
 * work, a too large tolerance can't flood the page. The values are those
 * binarized (channel or ink colors), the tolerance is kept for the next
 * time.</p>
 */
public class WandTool {

    public static final int DEFAULT_TOLERANCE = 12;
    /** Screen pixels to drag per tolerance step. */
    public static final int PIXELS_PER_STEP = 2;

    private static final Color ADD_COLOR = new Color(0, 190, 255, 200);
    private static final Color ERASE_COLOR = new Color(255, 140, 0, 220);

    private final LayeredImagePanel viewer;
    private final BitmapRecorder recorder;
    private final Bitmap bitmap;
    private final Layer bitmapLayer;
    private final Supplier<byte[]> values;
    private final BooleanSupplier brightInk;
    private final Consumer<String> status;
    /** What would change, shown while dragging. */
    private final Bitmap preview;
    private final Layer previewLayer;

    private boolean active = false;
    private int tolerance = DEFAULT_TOLERANCE;

    // While dragging (pressed != null)
    private Point pressed;
    private boolean adding;
    private int startTolerance;
    private int seedValue;
    private Point seed;
    private Rectangle clip;
    private byte[] pixelValues;
    private boolean flip;
    private Flood area;



    /**
     * @param recorder Of the ink: every use becomes one undoable edit.
     * @param bitmapLayer Shows the ink: signalled after every change.
     * @param values Value per pixel of the image (row by row), as binarized;
     *        asked at every press (should be cached).
     * @param brightInk If ink is at the bright end of the values.
     * @param status Gets the tolerance & size while dragging, the result after.
     */
    public WandTool(final LayeredImagePanel viewer, final BitmapRecorder recorder, final Layer bitmapLayer,
            final Supplier<byte[]> values, final BooleanSupplier brightInk, final Consumer<String> status) {
        this.viewer = Objects.requireNonNull(viewer);
        this.recorder = Objects.requireNonNull(recorder);
        bitmap = recorder.getBitmap();
        this.bitmapLayer = Objects.requireNonNull(bitmapLayer);
        this.values = Objects.requireNonNull(values);
        this.brightInk = Objects.requireNonNull(brightInk);
        this.status = Objects.requireNonNull(status);
        preview = new Bitmap(bitmap.getWidth(), bitmap.getHeight());
        previewLayer = new Layer("Wand", preview.createImage(ADD_COLOR)) {
            @Override
            protected boolean hasToggleButton() {
                return false;
            }
        };

        final MouseAdapter mouseHandler = new MouseAdapter() {
            @Override
            public void mousePressed(final MouseEvent e) {
                if(active && pressed == null
                        && (SwingUtilities.isLeftMouseButton(e) || SwingUtilities.isRightMouseButton(e))) {
                    final Point pixel = viewer.viewToPixel(e.getPoint());
                    if(pixel != null) {
                        press(pixel, e.getPoint(), SwingUtilities.isLeftMouseButton(e));
                    }
                }
            }

            @Override
            public void mouseDragged(final MouseEvent e) {
                if(pressed != null) {
                    setTolerance(startTolerance + (e.getX() - pressed.x) / PIXELS_PER_STEP);
                }
            }

            @Override
            public void mouseReleased(final MouseEvent e) {
                if(pressed != null && (SwingUtilities.isLeftMouseButton(e) == adding)) {
                    commit();
                }
            }
        };
        viewer.getView().addMouseListener(mouseHandler);
        viewer.getView().addMouseMotionListener(mouseHandler);
        viewer.getView().addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(final KeyEvent e) {
                if(e.getKeyCode() == KeyEvent.VK_ESCAPE && pressed != null) {
                    cancel();
                    status.accept("Cancelled");
                    e.consume();
                }
            }
        });
    }



    /** @param active If left & right drags grow (instead of left drags panning). */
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

    /** @return If a drag is in progress. */
    public boolean isBusy() {
        return pressed != null;
    }

    /**
     * Starts growing from a pixel; programmatic like a mouse press.
     *
     * @param pixel In the image.
     * @param viewPoint Where the mouse was pressed: dragging from there changes the tolerance.
     * @param add If ink is added, else erased.
     */
    public void press(final Point pixel, final Point viewPoint, final boolean add) {
        clip = viewer.getVisiblePixels();
        if(clip == null || !clip.contains(pixel) || recorder.isRecording()) {
            return;
        }
        pixelValues = values.get();
        flip = brightInk.getAsBoolean();
        pressed = new Point(viewPoint);
        adding = add;
        startTolerance = tolerance;
        seed = new Point(pixel);
        seedValue = value(pixel.x, pixel.y);
        previewLayer.setImage(preview.createImage(add ? ADD_COLOR : ERASE_COLOR));
        if(!viewer.getLayers().contains(previewLayer)) {
            viewer.addOverlay(previewLayer);
        }
        area = null;
        grow();
    }

    /** @return The pixel's value, ink at the low end. */
    private int value(final int x, final int y) {
        final int v = pixelValues[y * bitmap.getWidth() + x] & 0xFF;
        return flip ? 255 - v : v;
    }

    /** While dragging: grows again with another tolerance. */
    private void setTolerance(final int tolerance) {
        final int t = Math.max(0, Math.min(255, tolerance));
        if(t != this.tolerance) {
            this.tolerance = t;
            grow();
        }
    }

    private void grow() {
        if(area != null) {
            area.paint(preview, false);
        }
        final int lighter = seedValue + tolerance;
        final int darker = seedValue - tolerance;
        area = adding
                ? Flood.of(seed.x, seed.y, clip, true, false, (x, y) -> value(x, y) <= lighter)
                : Flood.of(seed.x, seed.y, clip, true, false, (x, y) -> {
                    final int v = value(x, y);
                    return v >= darker && v <= lighter;
                });
        area.paint(preview, true);
        previewLayer.contentChanged();
        status.accept(String.format(Locale.ROOT, "Tolerance %d: %,d px%s · Esc cancels", tolerance, area.getSize(),
                area.touchesEdge() ? " to the view's edge" : ""));
    }

    /** Ends the drag: adds or erases the grown pixels, as one undoable edit. */
    public void commit() {
        if(pressed == null) {
            return;
        }
        final Flood grown = area;
        final boolean add = adding;
        cancel();
        final long before = bitmap.count();
        recorder.begin();
        grown.paint(bitmap, add);
        recorder.end(add ? "Wand" : "Wand erase");
        bitmapLayer.contentChanged();
        status.accept(String.format(Locale.ROOT, "%s %,d px (tolerance %d)", add ? "Added" : "Erased",
                Math.abs(bitmap.count() - before), tolerance));
    }

    /** Ends the drag without changing the ink. */
    private void cancel() {
        if(area != null) {
            area.paint(preview, false);
            area = null;
        }
        pressed = null;
        pixelValues = null;
        viewer.removeOverlay(previewLayer);
    }
}
