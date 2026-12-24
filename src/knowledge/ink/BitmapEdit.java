package knowledge.ink;

import java.awt.Rectangle;
import javax.swing.undo.AbstractUndoableEdit;
import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;



/**
 * Undoable change of a {@link Bitmap}: keeps only the changed block (the
 * rows and byte columns containing changes), before and after. Created by a
 * {@link BitmapRecorder}.
 */
public final class BitmapEdit extends AbstractUndoableEdit {

    private final Bitmap bitmap;
    private final String name;
    /** Signalled after undo & redo, e.g. to repaint. */
    private final Runnable changed;
    private final int firstRow;
    private final int rows;
    private final int firstByte;
    private final int bytes;
    private final byte[] before;
    private final byte[] after;



    /**
     * @param old The bitmap's packed bits before the change, of the same layout.
     * @return The edit, {@code null} if nothing changed.
     */
    static BitmapEdit between(final Bitmap bitmap, final byte[] old, final String name, final Runnable changed) {
        final byte[] now = bitmap.data();
        final int stride = bitmap.stride();
        int first = 0;
        while(first < now.length && now[first] == old[first]) {
            first++;
        }
        if(first == now.length) {
            return null;
        }
        int last = now.length - 1;
        while(now[last] == old[last]) {
            last--;
        }
        final int firstRow = first / stride;
        final int lastRow = last / stride;
        // The changed byte columns within those rows
        int minByte = stride;
        int maxByte = -1;
        for(int y=firstRow; y<=lastRow; y++) {
            final int base = y * stride;
            for(int i=0; i<minByte; i++) {
                if(now[base + i] != old[base + i]) {
                    minByte = i;
                    break;
                }
            }
            for(int i=stride-1; i>maxByte; i--) {
                if(now[base + i] != old[base + i]) {
                    maxByte = i;
                    break;
                }
            }
        }
        return new BitmapEdit(bitmap, old, name, changed, firstRow, lastRow - firstRow + 1,
                minByte, maxByte - minByte + 1);
    }

    private BitmapEdit(final Bitmap bitmap, final byte[] old, final String name, final Runnable changed,
            final int firstRow, final int rows, final int firstByte, final int bytes) {
        this.bitmap = bitmap;
        this.name = name;
        this.changed = changed;
        this.firstRow = firstRow;
        this.rows = rows;
        this.firstByte = firstByte;
        this.bytes = bytes;
        before = new byte[rows * bytes];
        after = new byte[rows * bytes];
        copyBlock(old, before);
        copyBlock(bitmap.data(), after);
    }

    private void copyBlock(final byte[] from, final byte[] block) {
        final int stride = bitmap.stride();
        for(int r=0; r<rows; r++) {
            System.arraycopy(from, (firstRow + r) * stride + firstByte, block, r * bytes, bytes);
        }
    }

    private void restore(final byte[] block) {
        final byte[] data = bitmap.data();
        final int stride = bitmap.stride();
        for(int r=0; r<rows; r++) {
            System.arraycopy(block, r * bytes, data, (firstRow + r) * stride + firstByte, bytes);
        }
        if(changed != null) {
            changed.run();
        }
    }



    @Override
    public void undo() throws CannotUndoException {
        super.undo();
        restore(before);
    }

    @Override
    public void redo() throws CannotRedoException {
        super.redo();
        restore(after);
    }

    @Override
    public String getPresentationName() {
        return name;
    }

    /** @return The pixels the change lies within (whole bytes, so up to 7 px wider). */
    public Rectangle getBounds() {
        final int x = firstByte * 8;
        return new Rectangle(x, firstRow, Math.min(bytes * 8, bitmap.getWidth() - x), rows);
    }
}
