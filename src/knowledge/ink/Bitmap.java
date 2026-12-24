package knowledge.ink;

import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.IndexColorModel;
import java.awt.image.MultiPixelPackedSampleModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.util.Arrays;



/**
 * Binary mask of an image: one bit per pixel, set = foreground (e.g. ink).
 *
 * <p>Packed like {@link BufferedImage#TYPE_BYTE_BINARY}: rows of
 * {@code (width + 7) / 8} bytes, the leftmost pixel in the most significant
 * bit, unused bits at the end of a row are always 0. So
 * {@link #createImage(Color)} can show it without copying.</p>
 */
public final class Bitmap {

    private final int width;
    private final int height;
    /** Bytes per row. */
    private final int stride;
    private final byte[] data;



    /** Creates an empty (all background) bitmap. */
    public Bitmap(final int width, final int height) throws IllegalArgumentException {
        if(width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Invalid size: " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
        stride = (width + 7) >>> 3;
        final long size = (long)stride * height;
        if(size > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Too large: " + width + "x" + height);
        }
        data = new byte[(int)size];
    }



    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    /** @return If the pixel is foreground. */
    public boolean get(final int x, final int y) throws IndexOutOfBoundsException {
        checkBounds(x, y);
        return (data[y * stride + (x >>> 3)] & (0x80 >>> (x & 7))) != 0;
    }

    /** @param value {@code true} = foreground. */
    public void set(final int x, final int y, final boolean value) throws IndexOutOfBoundsException {
        checkBounds(x, y);
        final int index = y * stride + (x >>> 3);
        final int mask = 0x80 >>> (x & 7);
        data[index] = (byte)(value ? data[index] | mask : data[index] & ~mask);
    }

    /**
     * Sets a horizontal span of pixels.
     *
     * @param x0 First pixel, inclusive.
     * @param x1 Last pixel, inclusive, &ge; x0.
     */
    public void setSpan(final int y, final int x0, final int x1, final boolean value)
            throws IndexOutOfBoundsException {
        checkBounds(x0, y);
        checkBounds(x1, y);
        if(x1 < x0) {
            throw new IndexOutOfBoundsException("Span " + x0 + ".." + x1);
        }
        final int base = y * stride;
        final int first = base + (x0 >>> 3);
        final int last = base + (x1 >>> 3);
        // Bits from x0 to the end of its byte, and from the start of x1's byte to x1
        final int firstMask = 0xFF >>> (x0 & 7);
        final int lastMask = (0xFF00 >>> ((x1 & 7) + 1)) & 0xFF;
        if(first == last) {
            setBits(first, firstMask & lastMask, value);
        } else {
            setBits(first, firstMask, value);
            Arrays.fill(data, first + 1, last, value ? (byte)0xFF : 0);
            setBits(last, lastMask, value);
        }
    }

    /**
     * Sets the pixels whose centers lie within a circle (clipped to the
     * bitmap), e.g. a round brush. Pixel (x, y) has its center at
     * (x + 0.5, y + 0.5). Small circles are blocky: diameter 1 centered on
     * a pixel center is that pixel, 2 centered on a pixel corner the 2
     * &times; 2 pixels around it, 3 a 3 &times; 3 square, 5 a disc.
     */
    public void fillCircle(final double centerX, final double centerY, final double diameter, final boolean value) {
        final double radius = diameter / 2;
        // Tolerance: centers exactly on the circle belong to it, despite rounding
        final double r2 = radius * radius + 1e-9;
        final int y0 = (int)Math.max(0, Math.floor(centerY - radius - 0.5));
        final int y1 = (int)Math.min(height - 1, Math.ceil(centerY + radius - 0.5));
        for(int y=y0; y<=y1; y++) {
            final double dy = y + 0.5 - centerY;
            if(dy * dy > r2) {
                continue;
            }
            final double half = Math.sqrt(r2 - dy * dy);
            final int x0 = (int)Math.max(0, Math.ceil(centerX - half - 0.5));
            final int x1 = (int)Math.min(width - 1, Math.floor(centerX + half - 0.5));
            if(x0 <= x1) {
                setSpan(y, x0, x1, value);
            }
        }
    }

    private void setBits(final int index, final int mask, final boolean value) {
        data[index] = (byte)(value ? data[index] | mask : data[index] & ~mask);
    }

    /**
     * Copies a whole bitmap into this one, replacing the pixels it covers
     * (foreground and background).
     *
     * @param source Must fit completely at (x, y).
     * @throws IllegalArgumentException If it doesn't fit.
     */
    public void paste(final Bitmap source, final int x, final int y) throws IllegalArgumentException {
        if(x < 0 || y < 0 || (long)x + source.width > width || (long)y + source.height > height) {
            throw new IllegalArgumentException(source.width + "x" + source.height + " at (" + x + ", " + y
                    + ") doesn't fit into " + width + "x" + height);
        }
        final byte[] src = source.data;
        for(int row=0; row<source.height; row++) {
            final int srcRow = row * source.stride;
            final int dstRow = (y + row) * stride;
            if((x & 7) == 0) {
                // Byte aligned: whole bytes, then the remaining bits merged
                final int fullBytes = source.width >>> 3;
                System.arraycopy(src, srcRow, data, dstRow + (x >>> 3), fullBytes);
                final int rest = source.width & 7;
                if(rest != 0) {
                    final int index = dstRow + (x >>> 3) + fullBytes;
                    final int mask = (0xFF00 >>> rest) & 0xFF;
                    data[index] = (byte)((data[index] & ~mask) | (src[srcRow + fullBytes] & mask));
                }
            } else {
                for(int i=0; i<source.width; i++) {
                    final boolean set = (src[srcRow + (i >>> 3)] & (0x80 >>> (i & 7))) != 0;
                    final int dx = x + i;
                    final int index = dstRow + (dx >>> 3);
                    final int mask = 0x80 >>> (dx & 7);
                    data[index] = (byte)(set ? data[index] | mask : data[index] & ~mask);
                }
            }
        }
    }

    /**
     * @param region Within the bitmap.
     * @return A copy of the region.
     * @throws IllegalArgumentException If the region is empty or not within the bitmap.
     */
    public Bitmap crop(final Rectangle region) throws IllegalArgumentException {
        if(region.isEmpty() || !new Rectangle(width, height).contains(region)) {
            throw new IllegalArgumentException("Region " + region + " not within " + width + "x" + height);
        }
        final Bitmap result = new Bitmap(region.width, region.height);
        for(int row=0; row<region.height; row++) {
            final int srcRow = (region.y + row) * stride;
            final int dstRow = row * result.stride;
            for(int i=0; i<region.width; i++) {
                final int sx = region.x + i;
                if((data[srcRow + (sx >>> 3)] & (0x80 >>> (sx & 7))) != 0) {
                    result.data[dstRow + (i >>> 3)] |= (byte)(0x80 >>> (i & 7));
                }
            }
        }
        return result;
    }

    /** @return The smallest rectangle containing all foreground, {@code null} if there is none. */
    public Rectangle bounds() {
        int x0 = width, y0 = height, x1 = -1, y1 = -1;
        for(int y=0; y<height; y++) {
            final int row = y * stride;
            for(int i=0; i<stride; i++) {
                final int b = data[row + i] & 0xFF;
                if(b == 0) {
                    continue;
                }
                y0 = Math.min(y0, y);
                y1 = y;
                x0 = Math.min(x0, (i << 3) + Integer.numberOfLeadingZeros(b) - 24);
                x1 = Math.max(x1, (i << 3) + 7 - Integer.numberOfTrailingZeros(b));
            }
        }
        return x1 < 0 ? null : new Rectangle(x0, y0, x1 - x0 + 1, y1 - y0 + 1);
    }

    /** @return The number of foreground pixels. */
    public long count() {
        long count = 0;
        for(final byte b : data) {
            count += Integer.bitCount(b & 0xFF);
        }
        return count;
    }

    /**
     * Creates an image showing the bitmap: foreground in the given color,
     * background transparent. It shares the bits, so it shows later changes
     * too (repaint, e.g. by {@code Layer.contentChanged()}).
     *
     * @param color The foreground color, its alpha is respected.
     */
    public BufferedImage createImage(final Color color) {
        return createImage(new Color(0, 0, 0, 0), color);
    }

    /**
     * Creates an opaque image of the bitmap, black foreground on white, e.g.
     * to save it as PNG. It shares the bits like {@link #createImage(Color)}.
     */
    public BufferedImage createBinaryImage() {
        return createImage(Color.WHITE, Color.BLACK);
    }

    private BufferedImage createImage(final Color background, final Color foreground) {
        final IndexColorModel colorModel = new IndexColorModel(1, 2,
                new byte[] {(byte)background.getRed(), (byte)foreground.getRed()},
                new byte[] {(byte)background.getGreen(), (byte)foreground.getGreen()},
                new byte[] {(byte)background.getBlue(), (byte)foreground.getBlue()},
                new byte[] {(byte)background.getAlpha(), (byte)foreground.getAlpha()});
        // An external array: the buffer is untrackable, so Java2D never
        // caches a stale copy of it
        final WritableRaster raster = Raster.createPackedRaster(
                new DataBufferByte(data, data.length), width, height, 1, null);
        return new BufferedImage(colorModel, raster, false, null);
    }

    /**
     * Reads a bitmap from an image, e.g. one saved from
     * {@link #createBinaryImage()}: dark opaque pixels (luminance &lt; 128,
     * alpha &ge; 128) are foreground. 1-bit images are copied directly.
     */
    public static Bitmap fromImage(final BufferedImage image) {
        final Bitmap bitmap = new Bitmap(image.getWidth(), image.getHeight());
        if(!bitmap.copyPacked(image)) {
            final int[] row = new int[bitmap.width];
            for(int y=0; y<bitmap.height; y++) {
                image.getRGB(0, y, bitmap.width, 1, row, 0, bitmap.width);
                for(int x=0; x<bitmap.width; x++) {
                    if(isDark(row[x])) {
                        bitmap.data[y * bitmap.stride + (x >>> 3)] |= (byte)(0x80 >>> (x & 7));
                    }
                }
            }
        }
        return bitmap;
    }

    private static boolean isDark(final int argb) {
        return (argb >>> 24) >= 128 && Channel.LUMINANCE.value(argb) < 128;
    }

    /**
     * Copies the bits of a packed 1-bit image with a 2-color palette, inverted
     * if its index 0 is the dark one.
     *
     * @return If the image was of that kind and copied.
     */
    private boolean copyPacked(final BufferedImage image) {
        final Raster raster = image.getRaster();
        if(!(image.getColorModel() instanceof IndexColorModel)
                || !(raster.getSampleModel() instanceof MultiPixelPackedSampleModel)
                || !(raster.getDataBuffer() instanceof DataBufferByte)
                || raster.getSampleModelTranslateX() != 0 || raster.getSampleModelTranslateY() != 0
                || raster.getDataBuffer().getNumBanks() != 1) {
            return false;
        }
        final MultiPixelPackedSampleModel model = (MultiPixelPackedSampleModel)raster.getSampleModel();
        final IndexColorModel colors = (IndexColorModel)image.getColorModel();
        if(model.getPixelBitStride() != 1 || model.getDataBitOffset() != 0 || colors.getMapSize() > 2) {
            return false;
        }
        final boolean dark0 = isDark(colors.getRGB(0));
        final boolean dark1 = colors.getMapSize() > 1 && isDark(colors.getRGB(1));
        if(dark0 == dark1) {
            // All foreground or all background
            if(dark0) {
                Arrays.fill(data, (byte)0xFF);
                clearPadding();
            }
            return true;
        }
        final byte[] source = ((DataBufferByte)raster.getDataBuffer()).getData();
        final int offset = raster.getDataBuffer().getOffset();
        final int sourceStride = model.getScanlineStride();
        for(int y=0; y<height; y++) {
            System.arraycopy(source, offset + y * sourceStride, data, y * stride, stride);
        }
        if(dark0) {
            for(int i=0; i<data.length; i++) {
                data[i] = (byte)~data[i];
            }
        }
        clearPadding();
        return true;
    }

    /** Zeroes the unused bits at the end of each row. */
    private void clearPadding() {
        final int rest = width & 7;
        if(rest == 0) {
            return;
        }
        final byte mask = (byte)(0xFF00 >>> rest);
        for(int y=0; y<height; y++) {
            data[y * stride + stride - 1] &= mask;
        }
    }

    /** @return An independent copy. */
    public Bitmap copy() {
        final Bitmap copy = new Bitmap(width, height);
        System.arraycopy(data, 0, copy.data, 0, data.length);
        return copy;
    }

    /**
     * Clears the pixels set in the other bitmap (this AND NOT other).
     *
     * @param other Of the same size.
     */
    public void andNot(final Bitmap other) throws IllegalArgumentException {
        checkSize(other);
        for(int i=0; i<data.length; i++) {
            data[i] = (byte)(data[i] & ~other.data[i]);
        }
    }

    /**
     * Keeps only the pixels set in the other bitmap too (this AND other).
     *
     * @param other Of the same size.
     */
    public void and(final Bitmap other) throws IllegalArgumentException {
        checkSize(other);
        for(int i=0; i<data.length; i++) {
            data[i] &= other.data[i];
        }
    }

    /**
     * Sets the pixels set in the other bitmap too (this OR other).
     *
     * @param other Of the same size.
     */
    public void or(final Bitmap other) throws IllegalArgumentException {
        checkSize(other);
        for(int i=0; i<data.length; i++) {
            data[i] |= other.data[i];
        }
    }

    /** Swaps foreground and background. */
    public void invert() {
        for(int i=0; i<data.length; i++) {
            data[i] = (byte)~data[i];
        }
        clearPadding();
    }

    private void checkSize(final Bitmap other) throws IllegalArgumentException {
        if(other.width != width || other.height != height) {
            throw new IllegalArgumentException("Size " + other.width + "x" + other.height
                    + " differs from " + width + "x" + height);
        }
    }

    /** @return If both have the same size and pixels. */
    public boolean contentEquals(final Bitmap other) {
        return other != null && width == other.width && height == other.height
                && Arrays.equals(data, other.data);
    }



    /** The packed bits, for fast bulk access within the package. */
    byte[] data() {
        return data;
    }

    /** Bytes per row of {@link #data()}. */
    int stride() {
        return stride;
    }

    private void checkBounds(final int x, final int y) throws IndexOutOfBoundsException {
        if(x < 0 || y < 0 || x >= width || y >= height) {
            throw new IndexOutOfBoundsException("(" + x + ", " + y + ") outside " + width + "x" + height);
        }
    }
}
