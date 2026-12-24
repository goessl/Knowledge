package knowledge.ink;

import java.awt.Rectangle;
import java.util.Arrays;



/**
 * The connected area of pixels passing a test around a seed pixel, as
 * horizontal runs (scanline flood fill): e.g. a piece of ink, a hole in it,
 * or pixels of a similar shade in the image.
 *
 * <p>Fast for large areas: every pixel is tested about three times, the
 * runs need memory per run, not per pixel. The test is only called within a
 * clip rectangle.</p>
 */
public final class Flood {

    /** Which pixels belong to the area. */
    @FunctionalInterface
    public interface Test {
        boolean test(int x, int y);
    }

    private int[] rows = new int[64];
    private int[] starts = new int[64];
    private int[] ends = new int[64];
    private int count = 0;
    private long size = 0;
    private int minX = Integer.MAX_VALUE;
    private int minY = Integer.MAX_VALUE;
    private int maxX = -1;
    private int maxY = -1;
    private boolean touchesEdge = false;



    private Flood() {
    }

    /**
     * @param x Seed pixel.
     * @param y Seed pixel.
     * @param clip Pixels outside are never tested nor included, e.g. the image.
     * @param eightConnected If pixels touching at a corner belong together
     *        (ink), else only along edges (paper between 8-connected ink).
     * @param stopAtEdge If to stop as soon as the area reaches the clip's
     *        edge: then it's incomplete (e.g. paper that isn't enclosed).
     * @return The area; empty if the seed is outside the clip or fails the test.
     */
    public static Flood of(final int x, final int y, final Rectangle clip, final boolean eightConnected,
            final boolean stopAtEdge, final Test test) {
        final Flood flood = new Flood();
        if(!clip.contains(x, y) || !test.test(x, y)) {
            return flood;
        }
        final int left = clip.x;
        final int top = clip.y;
        final int right = clip.x + clip.width - 1;
        final int bottom = clip.y + clip.height - 1;
        final int reach = eightConnected ? 1 : 0;
        // Pixels already in the area, in clip coordinates
        final Bitmap visited = new Bitmap(clip.width, clip.height);
        final byte[] seen = visited.data();
        final int stride = visited.stride();
        // Seeds to grow from (x, y pairs); each passed the test when pushed
        int[] stack = new int[64];
        int stacked = 0;
        stack[stacked++] = x;
        stack[stacked++] = y;
        while(stacked > 0) {
            final int sy = stack[--stacked];
            final int sx = stack[--stacked];
            if(isSeen(seen, stride, sx - left, sy - top)) {
                continue;
            }
            int x0 = sx;
            while(x0 > left && !isSeen(seen, stride, x0 - 1 - left, sy - top) && test.test(x0 - 1, sy)) {
                x0--;
            }
            int x1 = sx;
            while(x1 < right && !isSeen(seen, stride, x1 + 1 - left, sy - top) && test.test(x1 + 1, sy)) {
                x1++;
            }
            visited.setSpan(sy - top, x0 - left, x1 - left, true);
            flood.add(sy, x0, x1);
            if(x0 == left || x1 == right || sy == top || sy == bottom) {
                flood.touchesEdge = true;
                if(stopAtEdge) {
                    return flood;
                }
            }
            for(int ny=sy-1; ny<=sy+1; ny+=2) {
                if(ny < top || ny > bottom) {
                    continue;
                }
                final int a = Math.max(left, x0 - reach);
                final int b = Math.min(right, x1 + reach);
                boolean inRun = false;
                for(int nx=a; nx<=b; nx++) {
                    if(!isSeen(seen, stride, nx - left, ny - top) && test.test(nx, ny)) {
                        if(!inRun) {
                            if(stacked + 2 > stack.length) {
                                stack = Arrays.copyOf(stack, 2 * stack.length);
                            }
                            stack[stacked++] = nx;
                            stack[stacked++] = ny;
                            inRun = true;
                        }
                    } else {
                        inRun = false;
                    }
                }
            }
        }
        return flood;
    }

    private static boolean isSeen(final byte[] seen, final int stride, final int x, final int y) {
        return (seen[y * stride + (x >>> 3)] & (0x80 >>> (x & 7))) != 0;
    }

    private void add(final int y, final int x0, final int x1) {
        if(count == rows.length) {
            rows = Arrays.copyOf(rows, 2 * count);
            starts = Arrays.copyOf(starts, 2 * count);
            ends = Arrays.copyOf(ends, 2 * count);
        }
        rows[count] = y;
        starts[count] = x0;
        ends[count] = x1;
        count++;
        size += x1 - x0 + 1;
        minX = Math.min(minX, x0);
        maxX = Math.max(maxX, x1);
        minY = Math.min(minY, y);
        maxY = Math.max(maxY, y);
    }



    /** @return The number of pixels. */
    public long getSize() {
        return size;
    }

    /** @return The bounding box, {@code null} if empty. */
    public Rectangle getBounds() {
        return size == 0 ? null : new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
    }

    /** @return If a pixel of the area lies on the clip's edge. */
    public boolean touchesEdge() {
        return touchesEdge;
    }

    /**
     * Sets the area's pixels in a bitmap.
     *
     * @param bitmap Containing the area, e.g. the image's ink.
     * @param value {@code true}: foreground.
     */
    public void paint(final Bitmap bitmap, final boolean value) {
        for(int i=0; i<count; i++) {
            bitmap.setSpan(rows[i], starts[i], ends[i], value);
        }
    }
}
