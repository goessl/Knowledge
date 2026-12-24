package knowledge.ink;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.Objects;



/**
 * One layer of a {@link LayeredImagePanel}, in image coordinates (one unit is
 * one pixel of the panel's image).
 *
 * <p>By default it draws its image, top left at the image origin. Subclasses
 * may override {@link #paint(Graphics2D, Rectangle, double)} to draw anything else
 * (e.g. a selection's outline) in image coordinates.</p>
 *
 * <p>If the content of the image changes (e.g. a bitmap was recomputed in
 * place), call {@link #contentChanged()} so the panel repaints.</p>
 */
public class Layer {

    public static final String NAME_PROPERTY = "name";
    public static final String IMAGE_PROPERTY = "image";
    public static final String VISIBLE_PROPERTY = "visible";
    public static final String OPACITY_PROPERTY = "opacity";
    /** Fired by {@link #contentChanged()}, with {@code null} as old & new value. */
    public static final String CONTENT_PROPERTY = "content";

    private final PropertyChangeSupport changeSupport = new PropertyChangeSupport(this);

    private String name;
    private BufferedImage image;
    private boolean visible = true;
    private float opacity = 1;



    /**
     * @param name Shown e.g. on the layer's toggle button.
     * @param image May be {@code null} (nothing is drawn by default).
     */
    public Layer(final String name, final BufferedImage image) {
        this.name = Objects.requireNonNull(name);
        this.image = image;
    }



    /**
     * Draws the layer. The opacity is already applied as the composite.
     *
     * @param g In image coordinates, nearest neighbour interpolation.
     * @param region The visible part, in image coordinates. Drawing outside
     *        is clipped anyway, but needn't be done.
     * @param zoom Screen pixels per image pixel, e.g. for lines of constant
     *        width on screen: {@code 1 / zoom} is one screen pixel.
     */
    protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
        if(image != null) {
            drawPart(g, image, 0, 0, region, zoom);
        }
    }

    /**
     * Draws the visible part of an image, like {@link #paint}.
     *
     * @param x Where its left edge is.
     * @param y Where its top edge is.
     */
    static void drawPart(final Graphics2D g, final BufferedImage image, final int x, final int y,
            final Rectangle region, final double zoom) {
        final Rectangle r = region.intersection(new Rectangle(x, y, image.getWidth(), image.getHeight()));
        if(r.isEmpty()) {
            return;
        }
        if(zoom < 1 && image.getType() == BufferedImage.TYPE_BYTE_BINARY) {
            drawSampled(g, image, x, y, r);
            return;
        }
        g.drawImage(image,
                r.x, r.y, r.x + r.width, r.y + r.height,
                r.x - x, r.y - y, r.x - x + r.width, r.y - y + r.height,
                null);
    }

    /**
     * Draws a part of a bitmap's image zoomed out. Java2D would convert all
     * its pixels to 32 bit first: slow, and hundreds of MB for a large scan.
     * So only the pixels seen are read, the same ones: at the centers of the
     * screen pixels.
     */
    private static void drawSampled(final Graphics2D g, final BufferedImage image, final int x, final int y,
            final Rectangle part) {
        final AffineTransform toScreen = g.getTransform();
        final Rectangle screen = toScreen.createTransformedShape(part).getBounds();
        final int[] columns = new int[screen.width];
        for(int i=0; i<columns.length; i++) {
            columns[i] = (int)Math.floor((screen.x + i + 0.5 - toScreen.getTranslateX()) / toScreen.getScaleX());
        }
        final Raster bits = image.getRaster();
        final int[] colors = {image.getColorModel().getRGB(0), image.getColorModel().getRGB(1)};
        final int[] row = new int[screen.width];
        final BufferedImage sampled = new BufferedImage(screen.width, screen.height, BufferedImage.TYPE_INT_ARGB);
        for(int j=0; j<screen.height; j++) {
            final int py = (int)Math.floor((screen.y + j + 0.5 - toScreen.getTranslateY()) / toScreen.getScaleY());
            for(int i=0; i<columns.length; i++) {
                row[i] = part.contains(columns[i], py) ? colors[bits.getSample(columns[i] - x, py - y, 0)] : 0;
            }
            sampled.setRGB(0, j, row.length, 1, row, 0, row.length);
        }
        g.setTransform(new AffineTransform());
        g.drawImage(sampled, screen.x, screen.y, null);
        g.setTransform(toScreen);
    }

    /**
     * Draws the outline of a selection, one screen pixel wide: white under
     * black dashes, visible on any ground.
     */
    static void drawOutline(final Graphics2D g, final Shape shape, final double zoom) {
        final float pixel = (float)(1 / zoom);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(pixel));
        g.draw(shape);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(pixel, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10, new float[] {4 * pixel, 4 * pixel}, 0));
        g.draw(shape);
    }

    /**
     * @return If the panel shows a show/hide button for this layer. Override
     *         with {@code false} for layers of tools (e.g. a selection).
     */
    protected boolean hasToggleButton() {
        return true;
    }

    /** Signals that the content changed (e.g. the image's pixels), so it gets repainted. */
    public void contentChanged() {
        changeSupport.firePropertyChange(CONTENT_PROPERTY, null, null);
    }



    public String getName() {
        return name;
    }

    public void setName(final String name) {
        final String old = this.name;
        this.name = Objects.requireNonNull(name);
        changeSupport.firePropertyChange(NAME_PROPERTY, old, name);
    }

    public BufferedImage getImage() {
        return image;
    }

    public void setImage(final BufferedImage image) {
        final BufferedImage old = this.image;
        this.image = image;
        changeSupport.firePropertyChange(IMAGE_PROPERTY, old, image);
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(final boolean visible) {
        final boolean old = this.visible;
        this.visible = visible;
        changeSupport.firePropertyChange(VISIBLE_PROPERTY, old, visible);
    }

    /** @return In [0, 1], 0 = invisible, 1 = opaque. */
    public float getOpacity() {
        return opacity;
    }

    /** @param opacity Clamped to [0, 1], 0 = invisible, 1 = opaque. */
    public void setOpacity(final float opacity) {
        final float old = this.opacity;
        this.opacity = Math.max(0, Math.min(1, opacity));
        changeSupport.firePropertyChange(OPACITY_PROPERTY, old, this.opacity);
    }



    public void addPropertyChangeListener(final PropertyChangeListener listener) {
        changeSupport.addPropertyChangeListener(listener);
    }

    public void removePropertyChangeListener(final PropertyChangeListener listener) {
        changeSupport.removePropertyChangeListener(listener);
    }

    @Override
    public String toString() {
        return name;
    }
}
