package knowledge.ink;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;



/**
 * The ink stating a value on the image of its evidence, e.g. the pixels of
 * a handwritten forename: the smallest rectangle around them in image
 * pixels, and which of its pixels are ink, as a black and white PNG (small,
 * and any program can show it).
 * <p>
 * Immutable, never empty. Equal if position and PNG are.
 */
public final class Ink {

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final byte[] png;



    private Ink(final int x, final int y, final int width, final int height, final byte[] png) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.png = png;
    }

    /**
     * @param bitmap ink, e.g. of a part of the image
     * @param x where its left edge is in the image
     * @param y where its top edge is in the image
     * @return its ink cropped to where there is some, null if it has none
     */
    public static Ink of(final Bitmap bitmap, final int x, final int y) {
        final Rectangle bounds = bitmap.bounds();
        if(bounds == null) {
            return null;
        }
        final Bitmap cropped = bitmap.crop(bounds);
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try(final ImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
            final ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
            try {
                writer.setOutput(stream);
                writer.write(cropped.createBinaryImage());
            } finally {
                writer.dispose();
            }
        } catch(final IOException ex) {
            throw new UncheckedIOException("Writing ink failed: " + ex.getMessage(), ex); //in memory
        }
        return new Ink(x + bounds.x, y + bounds.y, bounds.width, bounds.height, out.toByteArray());
    }

    /**
     * @param x left edge in the image
     * @param y top edge in the image
     * @param png as {@link #getPng()} gave it
     * @throws IOException if it isn't a PNG with ink
     */
    public static Ink read(final int x, final int y, final byte[] png) throws IOException {
        if(x<0 || y<0) {
            throw new IOException("Ink at (" + x + ", " + y + ") is outside the image");
        }
        final Bitmap bitmap = decode(png);
        if(bitmap.bounds() == null) {
            throw new IOException("Ink at (" + x + ", " + y + ") has no ink");
        }
        return new Ink(x, y, bitmap.getWidth(), bitmap.getHeight(), png.clone());
    }

    private static Bitmap decode(final byte[] png) throws IOException {
        try(final ImageInputStream stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(png))) {
            final Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if(!readers.hasNext()) {
                throw new IOException("Ink isn't an image");
            }
            final ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                final BufferedImage image = reader.read(0);
                return Bitmap.fromImage(image);
            } catch(final RuntimeException ex) { //thrown by the reader on some damaged files
                throw new IOException("Ink isn't a readable image", ex);
            } finally {
                reader.dispose();
            }
        }
    }

    /** @return where it is in the image, in pixels */
    public Rectangle getBounds() {
        return new Rectangle(x, y, width, height);
    }

    /** @return its pixels within {@link #getBounds()}, a new bitmap */
    public Bitmap toBitmap() {
        try {
            return decode(png);
        } catch(final IOException ex) {
            throw new UncheckedIOException(ex); //checked when made
        }
    }

    /**
     * @param px x in the image
     * @param py y in the image
     * @return whether that pixel is ink
     */
    public boolean contains(final int px, final int py) {
        return getBounds().contains(px, py) && toBitmap().get(px - x, py - y);
    }

    /** @return the black and white PNG of {@link #getBounds()}, a copy */
    public byte[] getPng() {
        return png.clone();
    }



    @Override
    public int hashCode() {
        return 31 * (31 * x + y) + Arrays.hashCode(png);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Ink other = (Ink)obj;
        return x==other.x && y==other.y && Arrays.equals(png, other.png);
    }

    @Override
    public String toString() {
        return "ink " + width + "x" + height + " at (" + x + ", " + y + ")";
    }
}
