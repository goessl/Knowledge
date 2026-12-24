package knowledge.ink;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;
import java.util.Random;
import javax.swing.undo.UndoManager;
import org.junit.Test;
import static org.junit.Assert.*;



public class InkTest {

    /** @return a bitmap with the pixels set, given as x, y pairs */
    static Bitmap bitmap(final int width, final int height, final int... pixels) {
        final Bitmap bitmap = new Bitmap(width, height);
        for(int i=0; i<pixels.length; i+=2) {
            bitmap.set(pixels[i], pixels[i+1], true);
        }
        return bitmap;
    }

    /** A word somewhere in the image. */
    static Ink word() {
        return Ink.of(bitmap(20, 10, 3, 2, 7, 5, 4, 2), 100, 50);
    }

    @Test
    public void inkIsCroppedToWhereThereIsSome() {
        final Ink ink = word();
        assertEquals(new Rectangle(103, 52, 5, 4), ink.getBounds());
        final Bitmap pixels = ink.toBitmap();
        assertEquals(5, pixels.getWidth());
        assertEquals(4, pixels.getHeight());
        assertEquals(3, pixels.count());
        assertTrue(pixels.get(0, 0));
        assertTrue(pixels.get(1, 0));
        assertTrue(pixels.get(4, 3));
        assertTrue(ink.contains(107, 55));
        assertFalse(ink.contains(105, 53));
        assertFalse(ink.contains(0, 0));
        assertNull("no ink", Ink.of(new Bitmap(20, 10), 0, 0));
    }

    @Test
    public void inkIsStoredAsPng() throws IOException {
        final Ink ink = word();
        final byte[] png = ink.getPng();
        assertEquals((byte)0x89, png[0]);
        assertEquals('P', png[1]);
        final Ink read = Ink.read(103, 52, png);
        assertEquals(ink, read);
        assertEquals(ink.hashCode(), read.hashCode());
        assertNotEquals(ink, Ink.read(104, 52, png));
        assertTrue(read.toBitmap().contentEquals(ink.toBitmap()));
        //also as any other program writes it
        final BufferedImage gray = new BufferedImage(3, 2, BufferedImage.TYPE_BYTE_GRAY);
        gray.getRaster().setSample(1, 1, 0, 255);
        assertEquals(new Rectangle(0, 0, 3, 2), Ink.of(Bitmap.fromImage(gray), 0, 0).getBounds());
    }

    @Test
    public void brokenInkIsRefused() {
        for(final byte[] png : Arrays.asList(new byte[] {1, 2, 3}, Ink.of(bitmap(4, 4, 1, 1), 0, 0).getPng())) {
            try {
                Ink.read(-1, 0, png);
                fail();
            } catch(final IOException expected) {
            }
        }
        try {
            Ink.read(0, 0, new byte[] {1, 2, 3});
            fail();
        } catch(final IOException expected) {
        }
        //damaged anywhere: an IOException, whatever the reader throws
        final byte[] whole = Ink.of(bitmap(40, 30, 1, 1, 35, 20), 0, 0).getPng();
        for(int i=0; i<whole.length; i++) {
            for(final int damage : new int[] {0x01, 0x80, 0xFF}) {
                final byte[] png = whole.clone();
                png[i] ^= (byte)damage;
                try {
                    Ink.read(0, 0, png);
                } catch(final IOException expected) {
                }
            }
        }
        try { //all paper
            final java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new Bitmap(4, 4).createBinaryImage(), "png", png);
            Ink.read(0, 0, png.toByteArray());
            fail();
        } catch(final IOException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("no ink"));
        }
    }

    @Test
    public void inkMayLieInSeveralPlaces() {
        //a date: the year in the page's header, day and month in the row
        final Bitmap page = new Bitmap(300, 200);
        page.setSpan(10, 200, 240, true);
        page.setSpan(150, 20, 60, true);
        final Ink date = Ink.of(page, 0, 0);
        assertEquals(new Rectangle(20, 10, 221, 141), date.getBounds());
        assertTrue(date.contains(220, 10));
        assertTrue(date.contains(40, 150));
        assertFalse("between", date.contains(100, 80));
        assertEquals(82, date.toBitmap().count());
    }

    @Test
    public void changesAreUndoable() {
        final Bitmap ink = new Bitmap(100, 50);
        final UndoManager history = new UndoManager();
        final int[] changed = {0};
        final BitmapRecorder recorder = new BitmapRecorder(ink, () -> changed[0]++, history::addEdit);
        recorder.begin();
        ink.fillCircle(50.5, 20.5, 5, true);
        final BitmapEdit edit = recorder.end("Draw");
        assertEquals("Draw", edit.getPresentationName());
        assertTrue(edit.getBounds().contains(new Rectangle(48, 18, 5, 5)));
        final long drawn = ink.count();
        assertEquals(21, drawn);
        recorder.begin();
        assertNull("nothing changed", recorder.end("Erase"));
        history.undo();
        assertEquals(0, ink.count());
        history.redo();
        assertEquals(drawn, ink.count());
        assertEquals(2, changed[0]);
    }

    @Test
    public void lassoAndFillFindTheirPixels() {
        //the pixels whose centres lie inside, clipped to the bitmap
        final java.util.List<Point2D.Double> square = Arrays.asList(new Point2D.Double(2, 2),
                new Point2D.Double(6, 2), new Point2D.Double(6, 5), new Point2D.Double(2, 5));
        assertEquals(12, LassoSelector.mask(square, 100, 100).count());
        assertEquals(new Rectangle(2, 2, 4, 3), LassoSelector.mask(square, 100, 100).bounds());
        assertEquals(4, LassoSelector.mask(square, 4, 4).count());

        //an o: its hole is enclosed, the paper around isn't
        final Bitmap o = new Bitmap(20, 20);
        for(int y=5; y<=10; y++) {
            o.setSpan(y, 5, 10, true);
        }
        for(int y=7; y<=8; y++) {
            o.setSpan(y, 7, 8, false);
        }
        final Rectangle all = new Rectangle(20, 20);
        final Flood hole = Flood.of(7, 7, all, false, true, (x, y) -> !o.get(x, y));
        assertFalse(hole.touchesEdge());
        assertEquals(4, hole.getSize());
        assertTrue(Flood.of(0, 0, all, false, true, (x, y) -> !o.get(x, y)).touchesEdge());
        final Flood piece = Flood.of(5, 5, all, true, false, o::get);
        assertEquals(32, piece.getSize());
        piece.paint(o, false);
        assertEquals(0, o.count());
    }

    @Test
    public void twoCutoffsKeepFaintInkTouchingCertainInk() {
        //a dark pixel with a faint stroke attached, and a faint speck on its own
        final BufferedImage image = new BufferedImage(10, 3, BufferedImage.TYPE_INT_RGB);
        for(int x=0; x<10; x++) {
            for(int y=0; y<3; y++) {
                image.setRGB(x, y, 250 * 0x010101);
            }
        }
        image.setRGB(1, 1, 10 * 0x010101);
        image.setRGB(2, 1, 120 * 0x010101);
        image.setRGB(3, 2, 120 * 0x010101); //diagonal: connected
        image.setRGB(8, 1, 120 * 0x010101);
        final Thresholder thresholder = new Thresholder(image, all(10, 3), Channel.LUMINANCE);
        final Bitmap ink = new Bitmap(10, 3);
        thresholder.hysteresis(50, 200, false, ink);
        assertEquals(3, ink.count());
        assertTrue(ink.get(1, 1));
        assertTrue(ink.get(2, 1));
        assertTrue(ink.get(3, 2));
        assertFalse(ink.get(8, 1));
        thresholder.threshold(200, false, ink);
        assertEquals("one cutoff keeps the speck", 4, ink.count());
        assertEquals(new Rectangle(1, 1, 8, 2), ink.bounds());
        assertEquals(new Rectangle(1, 1, 3, 2), ink.crop(new Rectangle(0, 0, 5, 3)).bounds());
    }

    private static Bitmap all(final int width, final int height) {
        final Bitmap all = new Bitmap(width, height);
        all.invert();
        return all;
    }

    @Test
    public void onlyInkInsideTheLassoIsDetected() {
        //paper with a word left and a darker, larger one right
        final BufferedImage image = new BufferedImage(30, 10, BufferedImage.TYPE_INT_RGB);
        for(int x=0; x<30; x++) {
            for(int y=0; y<10; y++) {
                final boolean left = x>=3 && x<8 && y>=4 && y<6;
                final boolean right = x>=14 && x<28 && y>=2 && y<8;
                image.setRGB(x, y, (left ? 120 : right ? 10 : 230) * 0x010101);
            }
        }
        final java.util.List<Point2D.Double> outline = Arrays.asList(new Point2D.Double(1, 1),
                new Point2D.Double(12, 1), new Point2D.Double(16, 5), new Point2D.Double(1, 9));
        final Bitmap lasso = LassoSelector.mask(outline, 30, 10);
        assertTrue("cuts the right word", lasso.get(14, 4));
        assertFalse(lasso.get(20, 5));
        final Thresholder thresholder = new Thresholder(image, lasso, Channel.LUMINANCE);
        long counted = 0;
        for(final long n : thresholder.getHistogram()) {
            counted += n;
        }
        assertEquals("only the selected pixels", lasso.count(), counted);
        assertEquals(10, thresholder.getHistogram()[120]);

        final Bitmap ink = new Bitmap(30, 10);
        thresholder.threshold(200, false, ink);
        assertTrue(ink.get(3, 4));
        assertFalse(ink.get(20, 5));
        final Bitmap outside = ink.copy();
        outside.andNot(lasso);
        assertEquals(0, outside.count());
        thresholder.threshold(256, false, ink);
        assertTrue("all of the selection", ink.contentEquals(lasso));
        thresholder.adaptive(5, 0.2, false, ink);
        ink.andNot(lasso);
        assertEquals(0, ink.count());

        //faint ink connected only through what the lasso leaves out isn't connected
        final BufferedImage bridge = new BufferedImage(5, 1, BufferedImage.TYPE_INT_RGB);
        final int[] values = {10, 120, 120, 120, 250};
        for(int x=0; x<5; x++) {
            bridge.setRGB(x, 0, values[x] * 0x010101);
        }
        final Bitmap parts = all(5, 1);
        parts.set(2, 0, false);
        final Bitmap found = new Bitmap(5, 1);
        new Thresholder(bridge, parts, Channel.LUMINANCE).hysteresis(50, 200, false, found);
        assertTrue(found.contentEquals(bitmap(5, 1, 0, 0, 1, 0)));

        //the colors are estimated from the selection too
        final InkColors colors = InkColors.estimate(image, bounds(30, 10, new Rectangle(0, 0, 12, 10)));
        assertEquals(new java.awt.Color(120, 120, 120), colors.getInk().get(0));
        assertEquals(new java.awt.Color(230, 230, 230), colors.getOther().get(0));
    }

    private static Bitmap bounds(final int width, final int height, final Rectangle r) {
        final Bitmap bitmap = new Bitmap(width, height);
        for(int y=r.y; y<r.y+r.height; y++) {
            bitmap.setSpan(y, r.x, r.x + r.width - 1, true);
        }
        return bitmap;
    }

    @Test
    public void bitmapsCombine() {
        final Bitmap a = bitmap(10, 2, 1, 0, 9, 1);
        final Bitmap b = bitmap(10, 2, 9, 1, 4, 1);
        final Bitmap both = a.copy();
        both.and(b);
        assertTrue(both.contentEquals(bitmap(10, 2, 9, 1)));
        a.or(b);
        assertTrue(a.contentEquals(bitmap(10, 2, 1, 0, 9, 1, 4, 1)));
    }

    private static BufferedImage painted(final Layer layer, final double x, final double y, final double zoom,
            final Rectangle region) {
        final BufferedImage screen = new BufferedImage(60, 50, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = screen.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 60, 50);
        g.translate(x, y);
        g.scale(zoom, zoom);
        layer.paint(g, region, zoom);
        g.dispose();
        return screen;
    }

    /** Zoomed out, bitmaps are drawn in another way than images: with the same result. */
    @Test
    public void inkLinesUpWithTheImageAtAnyZoom() {
        final Random random = new Random(1);
        final Bitmap bitmap = new Bitmap(100, 80);
        final BufferedImage image = new BufferedImage(100, 80, BufferedImage.TYPE_INT_ARGB);
        for(int i=0; i<3000; i++) {
            final int x = random.nextInt(100);
            final int y = random.nextInt(80);
            bitmap.set(x, y, true);
            image.setRGB(x, y, InkLayer.COLOR.getRGB());
        }
        final InkLayer ink = new InkLayer();
        ink.setInk(Arrays.asList(Ink.of(bitmap, 0, 0)), null);
        final Rectangle all = new Rectangle(100, 80);
        final Rectangle part = new Rectangle(13, 7, 50, 40);
        for(final double zoom : new double[] {0.1, 0.38, 0.5, 0.99, 1, 1.5, 4}) {
            for(final Rectangle region : new Rectangle[] {all, part}) {
                final BufferedImage expected = painted(new Layer("Image", image), 3.27, -2.61, zoom, region);
                for(final Layer layer : new Layer[] {ink, new Layer("Ink", bitmap.createImage(InkLayer.COLOR))}) {
                    final BufferedImage actual = painted(layer, 3.27, -2.61, zoom, region);
                    int different = 0;
                    for(int y=0; y<50; y++) {
                        for(int x=0; x<60; x++) {
                            if(expected.getRGB(x, y) != actual.getRGB(x, y)) {
                                different++;
                            }
                        }
                    }
                    assertEquals(layer + " at " + zoom, 0, different);
                }
            }
        }
    }
}
