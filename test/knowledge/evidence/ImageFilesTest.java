package knowledge.evidence;

import betterswing.blobs.ImmutableBlob;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;



public class ImageFilesTest {

    private static byte[] file(final String format, final Color color) throws IOException {
        final BufferedImage image = new BufferedImage(100, 80, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 100, 80);
        g.dispose();
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, format, out));
        return out.toByteArray();
    }

    @Test
    public void damagedImagesDontThrow() throws IOException {
        for(final String format : new String[]{"png", "jpg", "gif", "bmp"}) {
            final byte[] file = file(format, Color.RED);
            assertNotNull(format, ImageFiles.read(Image.of(new ImmutableBlob(file))));
            for(int length=1; length<file.length; length+=1+file.length/200) {
                ImageFiles.read(Image.of(new ImmutableBlob(Arrays.copyOf(file, length))));
            }
        }
    }

    private static BufferedImage written(final BufferedImage image) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", out));
        return ImageFiles.read(Image.of(new ImmutableBlob(out.toByteArray())));
    }

    @Test
    public void colorsAreReadAsTheyAreShown() throws IOException {
        final BufferedImage gray = new BufferedImage(4, 1, BufferedImage.TYPE_BYTE_GRAY);
        final BufferedImage gray16 = new BufferedImage(4, 1, BufferedImage.TYPE_USHORT_GRAY);
        final int[] values = {0, 60, 128, 255};
        for(int x=0; x<4; x++) {
            gray.getRaster().setSample(x, 0, 0, values[x]);
            gray16.getRaster().setSample(x, 0, 0, values[x] * 257);
        }
        for(int x=0; x<4; x++) {
            assertEquals(new Color(values[x], values[x], values[x]), new Color(written(gray).getRGB(x, 0)));
            assertEquals(new Color(values[x], values[x], values[x]), new Color(written(gray16).getRGB(x, 0)));
        }
        //transparent black is seen as white, not as ink
        final BufferedImage transparent = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        transparent.setRGB(1, 0, 0xFF102030);
        assertEquals(Color.WHITE, new Color(written(transparent).getRGB(0, 0)));
        assertEquals(new Color(0x102030), new Color(written(transparent).getRGB(1, 0)));
    }

    /** @return the color in the middle of the preview, once it's loaded */
    private static Color preview(final ThumbnailCache cache, final Image image) throws Exception {
        final CountDownLatch loaded = new CountDownLatch(1);
        final Icon[] icon = new Icon[1];
        SwingUtilities.invokeAndWait(() -> cache.get(image, loaded::countDown));
        assertTrue("wasn't shown before", loaded.await(20, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> icon[0] = cache.get(image, () -> { }));
        return new Color(((BufferedImage)((ImageIcon)icon[0]).getImage())
                .getRGB(ThumbnailCache.SIZE/2, ThumbnailCache.SIZE/2));
    }

    @Test
    public void replacedImagesGetANewPreview() throws Exception {
        final byte[][] stored = {file("png", Color.RED)};
        final Image.Store store = key -> new ImmutableBlob(stored[0]);
        final ThumbnailCache cache = new ThumbnailCache();
        final Image before = Image.stored(store, 1);
        assertEquals(Color.RED, preview(cache, before));
        stored[0] = file("png", Color.BLUE);
        assertEquals(Color.BLUE, preview(cache, Image.stored(store, 1)));
        assertNotNull(before); //not collected until now
    }
}
