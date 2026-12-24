package knowledge.ink;

import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.undo.UndoableEdit;



/**
 * Turns changes of a {@link Bitmap} into undoable edits, whatever made them
 * (brush strokes, removed regions, binarizing): {@link #begin()} remembers
 * the bitmap, {@link #end(String)} posts the difference as one
 * {@link BitmapEdit}, if there is any.
 *
 * <p>Begin copies the whole bitmap (fast: one array copy), the edit keeps
 * only the changed block.</p>
 */
public final class BitmapRecorder {

    private final Bitmap bitmap;
    private final Runnable changed;
    private final Consumer<? super UndoableEdit> sink;
    /** The bitmap when recording began; kept between recordings to avoid reallocation. */
    private byte[] snapshot;
    private boolean recording = false;



    /**
     * @param changed Signalled after an edit's undo or redo changed the bitmap, e.g. its layer's
     * {@code contentChanged()}.
     * @param sink Receives the edits, e.g. an undo manager's {@code addEdit}.
     */
    public BitmapRecorder(final Bitmap bitmap, final Runnable changed, final Consumer<? super UndoableEdit> sink) {
        this.bitmap = Objects.requireNonNull(bitmap);
        this.changed = changed;
        this.sink = Objects.requireNonNull(sink);
    }



    public Bitmap getBitmap() {
        return bitmap;
    }

    /** @return If between {@link #begin()} and {@link #end(String)}. */
    public boolean isRecording() {
        return recording;
    }

    /**
     * Remembers the bitmap as it is now.
     *
     * @throws IllegalStateException If already recording.
     */
    public void begin() throws IllegalStateException {
        if(recording) {
            throw new IllegalStateException("Already recording");
        }
        final byte[] data = bitmap.data();
        if(snapshot == null || snapshot.length != data.length) {
            snapshot = new byte[data.length];
        }
        System.arraycopy(data, 0, snapshot, 0, data.length);
        recording = true;
    }

    /**
     * Posts the changes since {@link #begin()} to the sink as one edit.
     *
     * @param name What was done, e.g. "Draw" (shown as "Undo Draw").
     * @return The edit posted, {@code null} if nothing changed.
     * @throws IllegalStateException If not recording.
     */
    public BitmapEdit end(final String name) throws IllegalStateException {
        if(!recording) {
            throw new IllegalStateException("Not recording");
        }
        recording = false;
        final BitmapEdit edit = BitmapEdit.between(bitmap, snapshot, name, changed);
        if(edit != null) {
            sink.accept(edit);
        }
        return edit;
    }
}
