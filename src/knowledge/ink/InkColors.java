package knowledge.ink;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;



/**
 * Thresholding by color: picked ink colors and other colors (paper, printed
 * ruling, stains). The value of a pixel is its distance to the nearest ink
 * color relative to the nearest other color: 0 on an ink color, 255 on an
 * other one, 128 halfway. So dark ink stays at the low end, as with
 * {@link Channel#LUMINANCE}, and the same cutoffs work.
 *
 * <p>Distances are measured in CIELAB, which follows perceived differences
 * of hue as well as of brightness: blue printed ruling is far from brown ink
 * although it's about as dark, so with it picked as an other color it falls
 * to the paper side.</p>
 *
 * <p>Immutable. Colors are looked up quantized to 6 bits per channel (a
 * 256 KiB table, built on first use): fast enough for whole scans.</p>
 */
public final class InkColors implements ValueSource {

    /** Colors per list at most. */
    public static final int MAX_COLORS = 8;

    private static final int BITS = 6;
    private static final int LEVELS = 1 << BITS;
    /** sRGB to linear, per quantized level. */
    private static final double[] LINEAR = new double[LEVELS];
    static {
        for(int i=0; i<LEVELS; i++) {
            LINEAR[i] = linear(levelValue(i));
        }
    }

    private final List<Color> ink;
    private final List<Color> other;
    /** Value per quantized color, {@code null} until first used. */
    private byte[] table;



    /**
     * @param ink 1 to {@link #MAX_COLORS} colors of the ink (alpha ignored).
     * @param other 1 to {@link #MAX_COLORS} colors that aren't ink, e.g. the paper.
     */
    public InkColors(final List<Color> ink, final List<Color> other) throws IllegalArgumentException {
        this.ink = opaque(ink);
        this.other = opaque(other);
    }

    private static List<Color> opaque(final List<Color> colors) throws IllegalArgumentException {
        if(colors.isEmpty() || colors.size() > MAX_COLORS) {
            throw new IllegalArgumentException("Needs 1 to " + MAX_COLORS + " colors: " + colors.size());
        }
        final List<Color> list = new ArrayList<>(colors.size());
        for(final Color c : colors) {
            list.add(new Color(c.getRGB() & 0xFFFFFF));
        }
        return Collections.unmodifiableList(list);
    }

    /**
     * Estimates the colors of an image: the mean colors of its dark and its
     * bright pixels, split by the Otsu cutoff of their luminance.
     *
     * @param selected The pixels that count, of the image's size.
     */
    public static InkColors estimate(final BufferedImage image, final Bitmap selected) {
        final int width = image.getWidth();
        final long[] counts = new long[256];
        final long[][] sums = new long[256][3];
        final RowReader reader = new RowReader(image);
        final int[] row = new int[width];
        for(int y=0; y<image.getHeight(); y++) {
            reader.read(y, row);
            for(int x=0; x<width; x++) {
                if(!selected.get(x, y)) {
                    continue;
                }
                final int argb = row[x];
                final int v = Channel.LUMINANCE.value(argb);
                counts[v]++;
                final long[] sum = sums[v];
                sum[0] += (argb >> 16) & 0xFF;
                sum[1] += (argb >> 8) & 0xFF;
                sum[2] += argb & 0xFF;
            }
        }
        final int cutoff = Thresholder.otsu(counts);
        final Color dark = mean(counts, sums, 0, cutoff - 1);
        final Color bright = mean(counts, sums, cutoff, 255);
        return new InkColors(Collections.singletonList(dark != null ? dark : Color.BLACK),
                Collections.singletonList(bright != null ? bright : Color.WHITE));
    }

    /** @return The mean color of the luminance values [from, to], {@code null} if none. */
    private static Color mean(final long[] counts, final long[][] sums, final int from, final int to) {
        long n = 0;
        final long[] sum = new long[3];
        for(int v=from; v<=to; v++) {
            n += counts[v];
            for(int c=0; c<3; c++) {
                sum[c] += sums[v][c];
            }
        }
        if(n == 0) {
            return null;
        }
        return new Color((int)((sum[0] + n / 2) / n), (int)((sum[1] + n / 2) / n), (int)((sum[2] + n / 2) / n));
    }



    /** @return The ink colors, unmodifiable, opaque. */
    public List<Color> getInk() {
        return ink;
    }

    /** @return The colors that aren't ink, unmodifiable, opaque. */
    public List<Color> getOther() {
        return other;
    }

    /** @return With the color added to the ink; the oldest dropped beyond {@link #MAX_COLORS}. */
    public InkColors withInk(final Color color) {
        return new InkColors(added(ink, color), other);
    }

    /** @return With the color added to the others; the oldest dropped beyond {@link #MAX_COLORS}. */
    public InkColors withOther(final Color color) {
        return new InkColors(ink, added(other, color));
    }

    private static List<Color> added(final List<Color> colors, final Color color) {
        final List<Color> list = new ArrayList<>(colors);
        list.add(Objects.requireNonNull(color));
        return list.size() > MAX_COLORS ? list.subList(list.size() - MAX_COLORS, list.size()) : list;
    }

    /** @return Without the ink color at the index; unchanged if it's the only one. */
    public InkColors withoutInk(final int index) {
        return ink.size() < 2 ? this : new InkColors(removed(ink, index), other);
    }

    /** @return Without the other color at the index; unchanged if it's the only one. */
    public InkColors withoutOther(final int index) {
        return other.size() < 2 ? this : new InkColors(ink, removed(other, index));
    }

    private static List<Color> removed(final List<Color> colors, final int index) {
        final List<Color> list = new ArrayList<>(colors);
        list.remove(index);
        return list;
    }



    @Override
    public int value(final int argb) {
        byte[] t = table;
        if(t == null) {
            t = table = buildTable();
        }
        final int r = (argb >> (16 + 8 - BITS)) & (LEVELS - 1);
        final int g = (argb >> (8 + 8 - BITS)) & (LEVELS - 1);
        final int b = (argb >> (8 - BITS)) & (LEVELS - 1);
        return t[(r << (2 * BITS)) | (g << BITS) | b] & 0xFF;
    }

    private byte[] buildTable() {
        final double[][] inkLab = labs(ink);
        final double[][] otherLab = labs(other);
        final byte[] t = new byte[LEVELS * LEVELS * LEVELS];
        final double[] lab = new double[3];
        for(int r=0; r<LEVELS; r++) {
            for(int g=0; g<LEVELS; g++) {
                for(int b=0; b<LEVELS; b++) {
                    lab(LINEAR[r], LINEAR[g], LINEAR[b], lab);
                    final double toInk = nearest(lab, inkLab);
                    final double toOther = nearest(lab, otherLab);
                    final double sum = toInk + toOther;
                    t[(r << (2 * BITS)) | (g << BITS) | b] = (byte)(sum > 0 ? Math.round(255 * toInk / sum) : 128);
                }
            }
        }
        return t;
    }

    private static double[][] labs(final List<Color> colors) {
        final double[][] labs = new double[colors.size()][3];
        for(int i=0; i<labs.length; i++) {
            final Color c = colors.get(i);
            lab(linear(c.getRed()), linear(c.getGreen()), linear(c.getBlue()), labs[i]);
        }
        return labs;
    }

    private static double nearest(final double[] lab, final double[][] colors) {
        double best = Double.MAX_VALUE;
        for(final double[] c : colors) {
            final double dl = lab[0] - c[0];
            final double da = lab[1] - c[1];
            final double db = lab[2] - c[2];
            best = Math.min(best, dl * dl + da * da + db * db);
        }
        return Math.sqrt(best);
    }

    /** @return The 8-bit value in the middle of a quantized level. */
    private static int levelValue(final int level) {
        return (level << (8 - BITS)) + (1 << (7 - BITS));
    }

    /** @return The linear intensity of an sRGB value in [0, 255]. */
    private static double linear(final int value) {
        final double c = value / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /** CIELAB (D65) of linear sRGB. */
    private static void lab(final double r, final double g, final double b, final double[] lab) {
        final double x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047;
        final double y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b;
        final double z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883;
        final double fx = f(x);
        final double fy = f(y);
        final double fz = f(z);
        lab[0] = 116 * fy - 16;
        lab[1] = 500 * (fx - fy);
        lab[2] = 200 * (fy - fz);
    }

    private static double f(final double t) {
        return t > 216.0 / 24389 ? Math.cbrt(t) : (24389.0 / 27 * t + 16) / 116;
    }



    @Override
    public boolean equals(final Object obj) {
        return obj instanceof InkColors && ink.equals(((InkColors)obj).ink) && other.equals(((InkColors)obj).other);
    }

    @Override
    public int hashCode() {
        return 31 * ink.hashCode() + other.hashCode();
    }

    @Override
    public String toString() {
        return "Ink colors";
    }
}
