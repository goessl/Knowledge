package knowledge.evidence;

import betterswing.blobs.ImmutableBlob;
import java.io.IOException;
import java.util.Objects;



/**
 * The image of an evidence. Stored images are read only when needed, e.g.
 * for a thumbnail or the evidence dialog: a thousand scans don't fit into
 * memory. New images, e.g. a chosen file, are in memory until stored.
 * <p>
 * Immutable. Images in memory are equal if their bytes are, stored ones if
 * they are the same image of the same store.
 */
public final class Image {

    /** Where stored images are read from, e.g. a database. */
    @FunctionalInterface
    public interface Store {
        /**
         * @param key the image's key in this store
         * @return the image's bytes
         * @throws IOException if reading fails, e.g. the store was closed
         */
        ImmutableBlob read(int key) throws IOException;
    }



    /** No image. */
    public static final Image NONE = new Image(new ImmutableBlob(), null, 0);

    /** the bytes, null if stored */
    private final ImmutableBlob data;
    private final Store store;
    private final int key;



    private Image(final ImmutableBlob data, final Store store, final int key) {
        this.data = data;
        this.store = store;
        this.key = key;
    }

    /**
     * @param data the bytes, e.g. a file; null or null data for no image
     * @return an image in memory
     */
    public static Image of(final ImmutableBlob data) {
        if(data==null || data.isNull()) {
            return NONE;
        }
        //a plain blob: a file blob is never equal to one
        return new Image(data.getClass()==ImmutableBlob.class ? data : new ImmutableBlob(data), null, 0);
    }

    /**
     * @param store where it is stored
     * @param key its key there
     * @return an image read from the store when needed
     */
    public static Image stored(final Store store, final int key) throws NullPointerException {
        return new Image(null, Objects.requireNonNull(store), key);
    }



    /** @return whether there is no image */
    public boolean isNone() {
        return data!=null && data.isNull();
    }

    /** @return whether it's read from a store when needed */
    public boolean isStored() {
        return data == null;
    }

    /**
     * @return the bytes, a null blob if there is no image; stored images are
     *         read each time, so don't keep them
     * @throws IOException if reading a stored image fails
     */
    public ImmutableBlob read() throws IOException {
        return data!=null ? data : store.read(key);
    }



    @Override
    public int hashCode() {
        return data!=null ? data.hashCode() : 31 * System.identityHashCode(store) + key;
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Image other = (Image)obj;
        return data!=null ? data.equals(other.data)
                          : store==other.store && key==other.key;
    }

    @Override
    public String toString() {
        return isStored() ? "stored image " + key : isNone() ? "no image" : data.getLength() + " bytes";
    }
}
