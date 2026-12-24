package knowledge.ink;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;



/**
 * Shows marked ink over the image: all of it in one color, the selected
 * value's in another.
 */
public class InkLayer extends Layer {

    /** Of all marked ink. */
    public static final Color COLOR = new Color(0x0050FF);
    /** Of the selected value's ink. */
    public static final Color SELECTED_COLOR = new Color(0xFF0000);

    private List<Ink> ink = Collections.emptyList();
    private Ink selected = null;
    /** Decoded once: ink to its image in {@link #COLOR}. */
    private final Map<Ink, BufferedImage> images = new HashMap<>();
    private final Map<Ink, BufferedImage> selectedImages = new HashMap<>();



    public InkLayer() {
        super("Ink", null);
        setOpacity(0.6f);
    }



    /**
     * @param ink all marked ink
     * @param selected the selected value's, null if none
     */
    public void setInk(final Collection<Ink> ink, final Ink selected) {
        this.ink = new ArrayList<>(ink);
        this.selected = selected;
        images.keySet().retainAll(this.ink);
        selectedImages.keySet().retainAll(Collections.singleton(selected));
        contentChanged();
    }

    private static BufferedImage image(final Map<Ink, BufferedImage> cache, final Ink ink, final Color color) {
        return cache.computeIfAbsent(ink, i -> i.toBitmap().createImage(color));
    }

    @Override
    protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
        for(final Ink marked : ink) {
            if(!marked.equals(selected) && marked.getBounds().intersects(region)) {
                final Rectangle bounds = marked.getBounds();
                drawPart(g, image(images, marked, COLOR), bounds.x, bounds.y, region, zoom);
            }
        }
        if(selected != null && selected.getBounds().intersects(region)) {
            final Rectangle bounds = selected.getBounds();
            drawPart(g, image(selectedImages, selected, SELECTED_COLOR), bounds.x, bounds.y, region, zoom);
        }
    }
}
