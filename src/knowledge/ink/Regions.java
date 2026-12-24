package knowledge.ink;

import java.awt.Rectangle;
import java.util.Arrays;



/**
 * The connected regions of a {@link Bitmap}'s foreground, 8-connected (pixels
 * touching at a corner belong together, as ink strokes do), or 4-connected
 * (only edges), e.g. for the background: the holes of 8-connected ink.
 *
 * <p>Labelled on runs (horizontal stretches of foreground) with union-find,
 * so it's fast and lean for large scans: memory and time grow with the
 * number of runs, not of pixels. Regions are numbered in scan order of their
 * first pixel (top to bottom, left to right).</p>
 */
public final class Regions {

    private final int count;
    /** Per region: number of pixels. */
    private final int[] sizes;
    /** Per region: bounding box, inclusive. */
    private final int[] minX, minY, maxX, maxY;

    /** Size of the bitmap labelled. */
    private final int width, height;
    /** Runs of row y: [rowStart[y], rowStart[y+1]). */
    private final int[] rowStart;
    /** Per run: first & last pixel (inclusive), region. */
    private final int[] runStart, runEnd, runLabel;



    private Regions(final int width, final int height,
            final int[] rowStart, final int[] runStart, final int[] runEnd, final int[] runLabel,
            final int count, final int[] sizes,
            final int[] minX, final int[] minY, final int[] maxX, final int[] maxY) {
        this.width = width;
        this.height = height;
        this.rowStart = rowStart;
        this.runStart = runStart;
        this.runEnd = runEnd;
        this.runLabel = runLabel;
        this.count = count;
        this.sizes = sizes;
        this.minX = minX;
        this.minY = minY;
        this.maxX = maxX;
        this.maxY = maxY;
    }



    /** Labels the foreground of the bitmap, 8-connected. */
    public static Regions of(final Bitmap bitmap) {
        return of(bitmap, true);
    }

    /**
     * Labels the foreground of the bitmap.
     *
     * @param eightConnected If pixels touching only at a corner belong
     * together; else only pixels sharing an edge.
     */
    public static Regions of(final Bitmap bitmap, final boolean eightConnected) {
        final int width = bitmap.getWidth();
        final int height = bitmap.getHeight();
        final byte[] data = bitmap.data();
        final int stride = bitmap.stride();

        // 1. Runs, row by row: [rowStart[y], rowStart[y+1]) are the runs of row y
        final int[] rowStart = new int[height + 1];
        IntList starts = new IntList();
        IntList ends = new IntList();
        for(int y=0; y<height; y++) {
            rowStart[y] = starts.size;
            final int base = y * stride;
            int x = 0;
            while(x < width) {
                final int b = data[base + (x >>> 3)] & 0xFF;
                if((x & 7) == 0 && b == 0) {
                    // A whole empty byte: the common case on paper
                    x += 8;
                    continue;
                }
                if((b & (0x80 >>> (x & 7))) == 0) {
                    x++;
                    continue;
                }
                final int start = x;
                x++;
                while(x < width) {
                    final int c = data[base + (x >>> 3)] & 0xFF;
                    if((x & 7) == 0 && c == 0xFF) {
                        x += 8;
                    } else if((c & (0x80 >>> (x & 7))) != 0) {
                        x++;
                    } else {
                        break;
                    }
                }
                // Full bytes may overshoot the width (unused bits are 0, so only
                // if the width is a multiple of 8: then it's exactly the width)
                final int end = Math.min(x, width) - 1;
                starts.add(start);
                ends.add(end);
            }
        }
        rowStart[height] = starts.size;
        final int runs = starts.size;
        final int[] runStart = starts.values;
        final int[] runEnd = ends.values;
        starts = null;
        ends = null;

        // 2. Union runs touching a run of the row above (8-connected: also diagonally)
        final int reach = eightConnected ? 1 : 0;
        final int[] parent = new int[runs];
        for(int i=0; i<runs; i++) {
            parent[i] = i;
        }
        for(int y=1; y<height; y++) {
            int a = rowStart[y - 1];
            final int aEnd = rowStart[y];
            int b = rowStart[y];
            final int bEnd = rowStart[y + 1];
            while(a < aEnd && b < bEnd) {
                if(runStart[a] <= runEnd[b] + reach && runStart[b] <= runEnd[a] + reach) {
                    union(parent, a, b);
                }
                // The one ending first can't touch any later run of the other row
                if(runEnd[a] < runEnd[b]) {
                    a++;
                } else {
                    b++;
                }
            }
        }

        // 3. Regions in order of their first run (the root is always the smallest index)
        final int[] label = new int[runs];
        int count = 0;
        for(int i=0; i<runs; i++) {
            final int root = find(parent, i);
            label[i] = root == i ? count++ : label[root];
        }
        final int[] sizes = new int[count];
        final int[] minX = new int[count];
        final int[] minY = new int[count];
        final int[] maxX = new int[count];
        final int[] maxY = new int[count];
        Arrays.fill(minX, Integer.MAX_VALUE);
        Arrays.fill(minY, Integer.MAX_VALUE);
        Arrays.fill(maxX, -1);
        Arrays.fill(maxY, -1);
        for(int y=0; y<height; y++) {
            for(int i=rowStart[y]; i<rowStart[y + 1]; i++) {
                final int r = label[i];
                sizes[r] += runEnd[i] - runStart[i] + 1;
                minX[r] = Math.min(minX[r], runStart[i]);
                maxX[r] = Math.max(maxX[r], runEnd[i]);
                minY[r] = Math.min(minY[r], y);
                maxY[r] = Math.max(maxY[r], y);
            }
        }
        return new Regions(width, height, rowStart,
                Arrays.copyOf(runStart, runs), Arrays.copyOf(runEnd, runs), label,
                count, sizes, minX, minY, maxX, maxY);
    }

    private static int find(final int[] parent, int i) {
        int root = i;
        while(parent[root] != root) {
            root = parent[root];
        }
        // Path compression
        while(parent[i] != root) {
            final int next = parent[i];
            parent[i] = root;
            i = next;
        }
        return root;
    }

    /** The smaller root wins: roots stay the first run in scan order. */
    private static void union(final int[] parent, final int a, final int b) {
        final int rootA = find(parent, a);
        final int rootB = find(parent, b);
        if(rootA < rootB) {
            parent[rootB] = rootA;
        } else if(rootB < rootA) {
            parent[rootA] = rootB;
        }
    }



    /** @return The number of regions. */
    public int getCount() {
        return count;
    }

    /** @return The number of pixels of the region. */
    public int getSize(final int region) {
        checkIndex(region);
        return sizes[region];
    }

    /** @return The bounding box of the region, in image coordinates. */
    public Rectangle getBounds(final int region) {
        checkIndex(region);
        return new Rectangle(minX[region], minY[region],
                maxX[region] - minX[region] + 1, maxY[region] - minY[region] + 1);
    }

    /** @return If the region has a pixel on the edge of the bitmap. */
    public boolean touchesBorder(final int region) {
        checkIndex(region);
        return minX[region] == 0 || minY[region] == 0 || maxX[region] == width - 1 || maxY[region] == height - 1;
    }

    /**
     * Sets the pixels of regions in a bitmap, e.g. fills holes labelled in
     * the inverted ink.
     *
     * @param bitmap Of the size labelled.
     * @param value {@code true}: foreground.
     * @param regions Indices of the regions.
     */
    public void paint(final Bitmap bitmap, final boolean value, final int... regions) throws IllegalArgumentException {
        if(bitmap.getWidth() != width || bitmap.getHeight() != height) {
            throw new IllegalArgumentException("Bitmap " + bitmap.getWidth() + "x" + bitmap.getHeight()
                    + " isn't the one labelled, " + width + "x" + height);
        }
        if(regions.length > 1) {
            // Many: one pass over all runs instead of the rows of each region
            final boolean[] erase = new boolean[count];
            for(final int region : regions) {
                checkIndex(region);
                erase[region] = true;
            }
            for(int y=0; y<height; y++) {
                for(int i=rowStart[y]; i<rowStart[y + 1]; i++) {
                    if(erase[runLabel[i]]) {
                        bitmap.setSpan(y, runStart[i], runEnd[i], value);
                    }
                }
            }
            return;
        }
        for(final int region : regions) {
            checkIndex(region);
            for(int y=minY[region]; y<=maxY[region]; y++) {
                for(int i=rowStart[y]; i<rowStart[y + 1]; i++) {
                    if(runLabel[i] == region) {
                        bitmap.setSpan(y, runStart[i], runEnd[i], value);
                    }
                }
            }
        }
    }

    private void checkIndex(final int region) throws IndexOutOfBoundsException {
        if(region < 0 || region >= count) {
            throw new IndexOutOfBoundsException("Region " + region + " of " + count);
        }
    }



    /** Growable int array, without boxing. */
    private static final class IntList {

        int[] values = new int[1 << 16];
        int size = 0;

        void add(final int value) {
            if(size == values.length) {
                values = Arrays.copyOf(values, (int)Math.min(Integer.MAX_VALUE - 8, 2L * size));
            }
            values[size++] = value;
        }
    }
}
