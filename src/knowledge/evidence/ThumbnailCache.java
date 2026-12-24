package knowledge.evidence;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;



/**
 * Small previews of evidence images, decoded in the background (scans can be
 * large). Only used on the event dispatch thread.
 */
public final class ThumbnailCache {

    public static final int SIZE = 56;

    /** A preview and the very image it's of: a stored one equals the one it replaced. */
    private static final class Thumbnail {
        final WeakReference<Image> image;
        final Icon icon;

        Thumbnail(final Image image, final Icon icon) {
            this.image = new WeakReference<>(image);
            this.icon = icon;
        }
    }

    private final Map<Image, Thumbnail> cache = new WeakHashMap<>();
    private final Set<Image> pending = new HashSet<>();
    /** Newest request first: after scrolling, the cells in view are waiting. */
    private final ExecutorService executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new LinkedBlockingDeque<Runnable>() {
                @Override
                public boolean offer(final Runnable task) {
                    return offerFirst(task);
                }
            }, r -> {
                final Thread thread = new Thread(r, "Thumbnails");
                thread.setDaemon(true);
                return thread;
            });
    private final Icon placeholder = new ImageIcon(blank(new Color(235, 235, 235)));
    private final Icon broken;



    public ThumbnailCache() {
        final BufferedImage image = blank(new Color(235, 235, 235));
        final Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(180, 0, 0));
        g.drawLine(16, 16, SIZE-16, SIZE-16);
        g.drawLine(SIZE-16, 16, 16, SIZE-16);
        g.dispose();
        broken = new ImageIcon(image);
    }



    private static BufferedImage blank(final Color color) {
        final BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, SIZE, SIZE);
        g.dispose();
        return image;
    }

    /**
     * @param image the image, stored ones are read in the background too
     * @param loaded called on the event dispatch thread once a preview that
     *        wasn't ready is
     * @return the preview, or a placeholder while it's loading
     */
    public Icon get(final Image image, final Runnable loaded) {
        if(image==null || image.isNone()) {
            return broken;
        }
        final Thumbnail cached = cache.get(image);
        if(cached!=null && cached.image.get()==image) {
            return cached.icon;
        }
        if(pending.add(image)) {
            executor.execute(() -> {
                final Icon thumbnail = load(image);
                SwingUtilities.invokeLater(() -> {
                    pending.remove(image);
                    cache.remove(image); //put would keep the old key
                    cache.put(image, new Thumbnail(image, thumbnail));
                    loaded.run();
                });
            });
        }
        return placeholder;
    }

    private Icon load(final Image image) {
        try(final InputStream in = image.read().getStream();
            final ImageInputStream stream = ImageIO.createImageInputStream(in)) {
            final Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if(!readers.hasNext()) {
                return broken;
            }
            final ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                //skip pixels of large scans while decoding
                final int longest = Math.max(reader.getWidth(0), reader.getHeight(0));
                final int step = Math.max(1, longest / (SIZE * 4));
                final ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return new ImageIcon(fit(reader.read(0, param)));
            } finally {
                reader.dispose();
            }
        } catch(final IOException | RuntimeException ex) {
            return broken;
        }
    }

    private static BufferedImage fit(final BufferedImage image) {
        final double scale = Math.min((double)SIZE / image.getWidth(),
                                      (double)SIZE / image.getHeight());
        final int w = Math.max(1, (int)Math.round(image.getWidth() * scale));
        final int h = Math.max(1, (int)Math.round(image.getHeight() * scale));
        final BufferedImage result = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(image, (SIZE-w)/2, (SIZE-h)/2, w, h, null);
        g.dispose();
        return result;
    }
}
