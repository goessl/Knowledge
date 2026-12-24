package knowledge.ink;

import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;



/**
 * Click tool for the ink (flood fill): clicking paper enclosed by ink fills
 * it with ink, e.g. the gaps inside thick strokes; clicking ink erases the
 * whole connected piece, e.g. a stain, a speck, a stray line. Each click is
 * one undoable edit.
 *
 * <p>Paper is grown 4-connected (the holes between 8-connected ink) and
 * refused if it reaches the edge of the image: it isn't enclosed, filling
 * would blacken the page. Large changes are confirmed first.</p>
 */
public class FillTool {

    /** Pixels from which a change is confirmed first. */
    public static final long CONFIRM_SIZE = 50_000;

    private final LayeredImagePanel viewer;
    private final BitmapRecorder recorder;
    private final Bitmap bitmap;
    private final Layer bitmapLayer;
    private final Consumer<String> status;
    private boolean active = false;



    /**
     * @param recorder Of the bitmap shown: every click becomes one undoable edit.
     * @param bitmapLayer Shows the bitmap: signalled after every change.
     * @param status Gets a message after each click, e.g. for a status line.
     */
    public FillTool(final LayeredImagePanel viewer, final BitmapRecorder recorder, final Layer bitmapLayer,
            final Consumer<String> status) {
        this.viewer = Objects.requireNonNull(viewer);
        this.recorder = Objects.requireNonNull(recorder);
        bitmap = recorder.getBitmap();
        this.bitmapLayer = Objects.requireNonNull(bitmapLayer);
        this.status = Objects.requireNonNull(status);
        viewer.getView().addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(final MouseEvent e) {
                if(active && SwingUtilities.isLeftMouseButton(e)) {
                    final Point pixel = viewer.viewToPixel(e.getPoint());
                    if(pixel != null) {
                        click(pixel.x, pixel.y);
                    }
                }
            }
        });
    }



    /** @param active If left clicks fill (instead of left drags panning). */
    public void setActive(final boolean active) {
        if(this.active == active) {
            return;
        }
        this.active = active;
        viewer.setLeftDragPans(!active);
        viewer.getView().setCursor(active ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : null);
    }

    /**
     * Fills the enclosed paper at the pixel, or erases the ink piece there.
     *
     * @return The pixels changed, 0 if none (not enclosed, cancelled, busy).
     */
    public long click(final int x, final int y) {
        if(recorder.isRecording()) {
            return 0;
        }
        final Rectangle all = new Rectangle(bitmap.getWidth(), bitmap.getHeight());
        final boolean ink = bitmap.get(x, y);
        final Flood area = ink
                ? Flood.of(x, y, all, true, false, bitmap::get)
                : Flood.of(x, y, all, false, true, (px, py) -> !bitmap.get(px, py));
        if(!ink && area.touchesEdge()) {
            status.accept("Not enclosed: this paper reaches the image edge");
            return 0;
        }
        final Rectangle b = area.getBounds();
        final String what = String.format(Locale.ROOT, "%s of %,d px (%d × %d px)",
                ink ? "the ink piece" : "the enclosed paper", area.getSize(), b.width, b.height);
        if(area.getSize() >= CONFIRM_SIZE && JOptionPane.showConfirmDialog(viewer,
                (ink ? "Erase " : "Fill ") + what + "?", ink ? "Erase piece" : "Fill",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
            return 0;
        }
        recorder.begin();
        area.paint(bitmap, !ink);
        recorder.end(ink ? "Erase piece" : "Fill");
        bitmapLayer.contentChanged();
        status.accept(String.format(Locale.ROOT, ink ? "Erased a piece of %,d px" : "Filled %,d px", area.getSize()));
        return area.getSize();
    }
}
