package knowledge.ink;

import java.awt.image.BufferedImage;
import java.util.Objects;



/**
 * Separates foreground (ink) from background (paper) by the values of a
 * {@link ValueSource} (a {@link Channel} or {@link InkColors}): by one
 * cutoff, by two cutoffs (hysteresis), or adaptively (Sauvola).
 *
 * <p>Keeps the values of the current source (one byte per pixel) and their
 * histogram, so thresholding again with other parameters is fast enough for
 * live previews.</p>
 *
 * <p>Only the selected pixels count, e.g. those inside a lasso: the others
 * aren't in the histogram and never become foreground.</p>
 */
public final class Thresholder {

    /** Number of bins of a histogram: one per channel value. */
    public static final int BINS = 256;

    private final BufferedImage image;
    /** The pixels that count, of the image's size. */
    private final Bitmap selected;
    private final int width;
    private final int height;

    private ValueSource source;
    /** Value of {@link #source} per pixel, row by row. */
    private byte[] values;
    /** Of {@link #source}. */
    private long[] histogram;
    /** Reused by {@link #hysteresis}, {@code null} until then. */
    private Bitmap strongMask, weakMask;



    /**
     * Reads the image; takes time for large images.
     *
     * @param selected The pixels that count, of the image's size.
     * @throws IllegalArgumentException If the image is too large, or the
     *         selection isn't of its size.
     */
    public Thresholder(final BufferedImage image, final Bitmap selected, final ValueSource source)
            throws IllegalArgumentException {
        this.image = Objects.requireNonNull(image);
        width = image.getWidth();
        height = image.getHeight();
        checkSize(selected);
        this.selected = selected;
        this.source = Objects.requireNonNull(source);
        values = values(image, source);
        histogram = histogramOfValues();
    }

    /**
     * Reads the values of a source for a whole image, e.g. for a tool
     * growing ink by the image; takes time for large images.
     *
     * @return One per pixel, row by row (unsigned).
     */
    public static byte[] values(final BufferedImage image, final ValueSource source) throws IllegalArgumentException {
        final int width = image.getWidth();
        final int height = image.getHeight();
        if((long)width * height > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Too large: " + width + "x" + height);
        }
        final byte[] values = new byte[width * height];
        final RowReader reader = new RowReader(image);
        final int[] row = new int[width];
        for(int y=0; y<height; y++) {
            reader.read(y, row);
            final int offset = y * width;
            for(int x=0; x<width; x++) {
                values[offset + x] = (byte)source.value(row[x]);
            }
        }
        return values;
    }

    private long[] histogramOfValues() {
        final long[] h = new long[BINS];
        final byte[] mask = selected.data();
        final int stride = selected.stride();
        for(int y=0; y<height; y++) {
            for(int x=0; x<width; x++) {
                if((mask[y * stride + (x >>> 3)] & (0x80 >>> (x & 7))) != 0) {
                    h[values[y * width + x] & 0xFF]++;
                }
            }
        }
        return h;
    }



    /** @return The number of selected pixels per value of the current source, a copy. */
    public long[] getHistogram() {
        return histogram.clone();
    }

    /** Reads the source's values from the image, if it changes; takes time for large images. */
    public void setSource(final ValueSource source) {
        Objects.requireNonNull(source);
        if(source.equals(this.source)) {
            return;
        }
        values = values(image, source);
        this.source = source;
        histogram = histogramOfValues();
    }

    /**
     * Thresholds the current values into the bitmap.
     *
     * @param cutoff A boundary between values, in [0, 256]: foreground are
     *        the values below it, or those from it up if
     *        {@code brightForeground}. So 0 and 256 make all or nothing
     *        foreground.
     * @param brightForeground If the foreground is brighter than the
     *        background (e.g. light ink on dark ground).
     * @param target Of the image's size; overwritten completely.
     */
    public void threshold(final int cutoff, final boolean brightForeground, final Bitmap target)
            throws IllegalArgumentException {
        checkSize(target);
        final boolean[] foreground = new boolean[BINS];
        for(int v=0; v<BINS; v++) {
            foreground[v] = brightForeground ? v >= cutoff : v < cutoff;
        }

        final byte[] data = target.data();
        final int stride = target.stride();
        for(int y=0; y<height; y++) {
            final int in = y * width;
            final int out = y * stride;
            for(int x=0; x<width; x+=8) {
                final int n = Math.min(8, width - x);
                int bits = 0;
                for(int i=0; i<n; i++) {
                    if(foreground[values[in + x + i] & 0xFF]) {
                        bits |= 0x80 >>> i;
                    }
                }
                data[out + (x >>> 3)] = (byte)bits;
            }
        }
        target.and(selected);
    }

    private void checkSize(final Bitmap target) throws IllegalArgumentException {
        if(target.getWidth() != width || target.getHeight() != height) {
            throw new IllegalArgumentException("Bitmap size " + target.getWidth() + "x" + target.getHeight()
                    + " differs from image size " + width + "x" + height);
        }
    }

    /**
     * Thresholds with two cutoffs (hysteresis): the strong one finds the
     * certain ink, the weak one adds only the fainter pixels connected to it
     * (8-connected). So faint hairlines stay attached to their strokes,
     * while faint specks, stains and bleed-through on their own are left
     * out.
     *
     * @param strong In [0, 256], the stricter cutoff (darker for dark ink);
     *        see {@link #threshold(int, boolean, Bitmap)}.
     * @param weak In [0, 256], the looser one; swapped with the strong one if
     *        it's stricter.
     * @param brightForeground See {@link #threshold(int, boolean, Bitmap)}.
     * @param target Of the image's size; overwritten completely.
     */
    public void hysteresis(final int strong, final int weak, final boolean brightForeground, final Bitmap target)
            throws IllegalArgumentException {
        checkSize(target);
        // The looser one includes more: for dark ink the larger value
        final int loose = brightForeground ? Math.min(strong, weak) : Math.max(strong, weak);
        final int strict = brightForeground ? Math.max(strong, weak) : Math.min(strong, weak);
        if(loose == strict) {
            threshold(loose, brightForeground, target);
            return;
        }
        if(strongMask == null) {
            strongMask = new Bitmap(width, height);
            weakMask = new Bitmap(width, height);
        }
        threshold(strict, brightForeground, strongMask);
        threshold(loose, brightForeground, weakMask);
        // From the certain ink, flood the fainter ink touching it
        java.util.Arrays.fill(target.data(), (byte)0);
        int[] stack = new int[1024];
        for(int y=0; y<height; y++) {
            for(int x=0; x<width; x++) {
                if(!strongMask.get(x, y) || target.get(x, y)) {
                    continue;
                }
                target.set(x, y, true);
                int size = 0;
                stack[size++] = y * width + x;
                while(size > 0) {
                    final int pixel = stack[--size];
                    final int px = pixel % width;
                    final int py = pixel / width;
                    for(int ny=Math.max(0, py - 1); ny<=Math.min(height - 1, py + 1); ny++) {
                        for(int nx=Math.max(0, px - 1); nx<=Math.min(width - 1, px + 1); nx++) {
                            if(weakMask.get(nx, ny) && !target.get(nx, ny)) {
                                target.set(nx, ny, true);
                                if(size == stack.length) {
                                    stack = java.util.Arrays.copyOf(stack, size * 2);
                                }
                                stack[size++] = ny * width + nx;
                            }
                        }
                    }
                }
            }
        }
    }

    /** Sauvola's dynamic range of the standard deviation, for 8-bit values. */
    private static final double SAUVOLA_RANGE = 128;

    /**
     * Thresholds adaptively (Sauvola): each pixel by a cutoff from the mean
     * m and standard deviation s of the values in a window around it,
     * m &middot; (1 + k &middot; (s / 128 &minus; 1)). Follows uneven paper,
     * light and stains across the image in one pass. The window sees the
     * paper around the selection too.
     *
     * @param window Width & height of the window in pixels, about two to
     *        three letter heights; made odd, at least 3.
     * @param k Sensitivity, usually 0.1 to 0.5: larger keeps less ink.
     * @param brightForeground See {@link #threshold(int, boolean, Bitmap)}.
     * @param target Of the image's size; overwritten completely.
     */
    public void adaptive(final int window, final double k, final boolean brightForeground, final Bitmap target)
            throws IllegalArgumentException {
        checkSize(target);
        final int r = Math.max(1, window / 2);
        final int flip = brightForeground ? 0xFF : 0;
        // Sums of the window's columns (rows y - r .. y + r), per column
        final long[] columnSum = new long[width];
        final long[] columnSquares = new long[width];
        final byte[] data = target.data();
        final int stride = target.stride();
        java.util.Arrays.fill(data, (byte)0);
        for(int y=0; y<Math.min(height, r); y++) {
            addRow(y, flip, +1, columnSum, columnSquares);
        }
        for(int y=0; y<height; y++) {
            if(y + r < height) {
                addRow(y + r, flip, +1, columnSum, columnSquares);
            }
            if(y - r - 1 >= 0) {
                addRow(y - r - 1, flip, -1, columnSum, columnSquares);
            }
            final int rows = Math.min(height - 1, y + r) - Math.max(0, y - r) + 1;
            long sum = 0;
            long squares = 0;
            for(int x=0; x<Math.min(width, r); x++) {
                sum += columnSum[x];
                squares += columnSquares[x];
            }
            final int offset = y * width;
            final int out = y * stride;
            for(int x=0; x<width; x++) {
                if(x + r < width) {
                    sum += columnSum[x + r];
                    squares += columnSquares[x + r];
                }
                if(x - r - 1 >= 0) {
                    sum -= columnSum[x - r - 1];
                    squares -= columnSquares[x - r - 1];
                }
                final int n = rows * (Math.min(width - 1, x + r) - Math.max(0, x - r) + 1);
                final double mean = (double)sum / n;
                final double deviation = Math.sqrt(Math.max(0, (double)squares / n - mean * mean));
                final double cutoff = mean * (1 + k * (deviation / SAUVOLA_RANGE - 1));
                if(((values[offset + x] & 0xFF) ^ flip) <= cutoff) {
                    data[out + (x >>> 3)] |= (byte)(0x80 >>> (x & 7));
                }
            }
        }
        target.and(selected);
    }

    private void addRow(final int y, final int flip, final int sign, final long[] sum, final long[] squares) {
        final int offset = y * width;
        for(int x=0; x<width; x++) {
            final int v = (values[offset + x] & 0xFF) ^ flip;
            sum[x] += sign * v;
            squares[x] += sign * v * v;
        }
    }

    /**
     * Otsu's method: the cutoff separating the histogram into two classes
     * with maximal between-class variance. Works well if the histogram is
     * bimodal (ink & paper peaks).
     *
     * @return The boundary b, a cutoff for {@link #threshold(int, boolean, Bitmap)}:
     *         the lower class is [0, b), the upper [b, 255].
     */
    public static int otsu(final long[] histogram) {
        long total = 0;
        double sum = 0;
        for(int i=0; i<histogram.length; i++) {
            total += histogram[i];
            sum += (double)i * histogram[i];
        }

        long lowerCount = 0;
        double lowerSum = 0;
        double bestVariance = -1;
        int best = 0;
        for(int t=0; t<histogram.length; t++) {
            lowerCount += histogram[t];
            if(lowerCount == 0) {
                continue;
            }
            final long upperCount = total - lowerCount;
            if(upperCount == 0) {
                break;
            }
            lowerSum += (double)t * histogram[t];
            final double meanDifference = lowerSum / lowerCount - (sum - lowerSum) / upperCount;
            final double variance = (double)lowerCount * upperCount * meanDifference * meanDifference;
            if(variance > bestVariance) {
                bestVariance = variance;
                best = t;
            }
        }
        return best + 1;
    }
}
