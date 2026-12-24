package knowledge.ink;

import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.ActionMap;
import javax.swing.Box;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;



/**
 * Image viewer with overlays for precisely inspecting images: zoom and pan,
 * always nearest neighbour (every image pixel stays a sharp square).
 *
 * <p>There is no scroll pane: the view paints all {@link Layer}s itself
 * through one transform (zoom + offset), so overlays line up with the image
 * pixel by pixel, no pixel line is left unfilled between them, and only the
 * visible part is drawn.</p>
 *
 * <p>The first layer is the image ({@link #getImageLayer()}), it defines the
 * image coordinates. Overlays ({@link #addOverlay(Layer)}) are drawn on top
 * in the order they were added. Each layer gets a toggle button in the tool
 * bar.</p>
 *
 * <p>Navigation is bounded by "the view center is inside the image": the
 * image can be moved until a corner reaches the center of the view. Zoom
 * bounds: from the smaller of 100% and fitting the image into the view, to
 * the larger of {@link #MAX_ZOOM} and fitting, but the zoomed image at most
 * {@link #MAX_DRAW_LENGTH} pixels long.</p>
 *
 * <ul>
 * <li>Mouse wheel: zoom around the mouse cursor</li>
 * <li>Shift + mouse wheel: scroll horizontally</li>
 * <li>Ctrl + mouse wheel: scroll vertically</li>
 * <li>Drag with left or middle mouse button: pan (left only if it isn't
 *     left to a tool, see {@link #setLeftDragPans(boolean)})</li>
 * <li>Space + drag with left mouse button: pan, whatever the tool</li>
 * <li>Ctrl + Plus / Ctrl + Minus: zoom in / out</li>
 * <li>Ctrl + 0: fit to view, Ctrl + 1: actual size (100%)</li>
 * <li>Arrow keys, Page Up/Down: scroll</li>
 * </ul>
 */
public class LayeredImagePanel extends JPanel {

    /**
     * Maximum zoom (one image pixel as 64 &times; 64 screen pixels), unless
     * fitting a tiny image into the view needs more.
     */
    public static final double MAX_ZOOM = 64;

    /**
     * Longest side the zoomed image may have. Beyond 2^24, integers aren't
     * exact in float anymore, which the hardware accelerated Java2D
     * pipelines use: pixel lines could go missing. Limits the zoom of huge
     * images only (longest side over 2^18 at {@link #MAX_ZOOM}).
     */
    public static final int MAX_DRAW_LENGTH = 1 << 24;

    /** Around the image. */
    public static final Color OUTSIDE_COLOR = new Color(0x505050);
    /** Below the layers, seen where all layers are hidden or transparent: a white pixel. */
    private static final BufferedImage CANVAS = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    static {
        CANVAS.setRGB(0, 0, 0xFFFFFF);
    }

    /** Steps for zooming in & out, continued by doubling/halving beyond. */
    private static final double[] ZOOM_LEVELS = {
        1.0/32, 1.0/24, 1.0/16, 1.0/12, 1.0/8, 1.0/6, 1.0/4, 1.0/3, 1.0/2, 2.0/3,
        1,
        1.5, 2, 3, 4, 6, 8, 12, 16, 24, 32, 48, 64
    };
    /** Relative tolerance when comparing zoom factors to the zoom levels. */
    private static final double ZOOM_EPSILON = 1e-6;
    /** Part of the view scrolled by a wheel notch or an arrow key. */
    private static final double UNIT_SCROLL = 0.1;
    /** Part of the view scrolled by Page Up/Down. */
    private static final double BLOCK_SCROLL = 0.9;
    /**
     * Most zoom steps per wheel event. More can't change anything (the
     * steps double/halve at the latest), and it bounds the work for absurd
     * wheel rotations.
     */
    private static final int MAX_WHEEL_STEPS = 100;
    /** Shown centered without an image. */
    private static final String NO_IMAGE_TEXT = "<null>";

    private final View view;
    private final MouseHandler mouseHandler = new MouseHandler();
    private final JToolBar toolBar;
    private final JLabel zoomLabel;
    private final JLabel positionLabel;
    private final JToolBar.Separator layerSeparator;
    /** The layer buttons follow this one in the tool bar. */
    private final JLabel layerLabel = new JLabel("Show ");
    private final Map<Layer, JToggleButton> layerButtons = new IdentityHashMap<>();
    /** If dragging with the left mouse button pans; else it's free for tools. */
    private boolean leftDragPans = true;
    /** While Space is held: left drags pan whatever the tool. */
    private boolean spaceDown = false;

    private final Action zoomInAction;
    private final Action zoomOutAction;
    private final Action actualSizeAction;
    private final Action fitAction;

    /** Index 0 is the image layer, if there is an image. */
    private final List<Layer> layers = new ArrayList<>();
    private final PropertyChangeListener layerListener = this::layerChanged;

    /** If the image is fitted into the view; {@link #zoom} & the center are ignored then. */
    private boolean fit = true;
    /**
     * Requested zoom factor if not {@link #fit}. The effective zoom
     * ({@link #getZoom()}) is this clamped to the current bounds.
     */
    private double zoom = 1;
    /** Image point shown at the center of the view, if not {@link #fit}. */
    private double centerX, centerY;
    /** Accumulated fractional wheel rotation (high resolution wheels, touchpads). */
    private double wheelRotation = 0;



    public LayeredImagePanel() {
        this(null);
    }

    public LayeredImagePanel(final BufferedImage image) {
        super(new BorderLayout());

        view = new View();

        zoomOutAction = createAction("-", "Zoom out (Ctrl + Minus)", this::zoomOut);
        zoomInAction = createAction("+", "Zoom in (Ctrl + Plus)", this::zoomIn);
        actualSizeAction = createAction("1:1", "Actual size (Ctrl + 1)", this::zoomToActualSize);
        fitAction = createAction("Fit", "Fit to view (Ctrl + 0)", this::zoomToFit);

        zoomLabel = fixedSizeLabel("10000%", SwingConstants.CENTER);
        positionLabel = fixedSizeLabel("x 00000, y 00000  #FFFFFF", SwingConstants.RIGHT);
        positionLabel.setToolTipText("Image pixel under the mouse");
        positionLabel.setText("");

        toolBar = new JToolBar();
        toolBar.setFloatable(false);
        addToolBarButton(zoomOutAction);
        toolBar.add(zoomLabel);
        addToolBarButton(zoomInAction);
        toolBar.addSeparator();
        addToolBarButton(actualSizeAction);
        addToolBarButton(fitAction);
        layerSeparator = new JToolBar.Separator();
        toolBar.add(layerSeparator);
        toolBar.add(layerLabel);
        toolBar.add(Box.createHorizontalGlue());
        toolBar.add(positionLabel);

        add(toolBar, BorderLayout.NORTH);
        add(view, BorderLayout.CENTER);

        // The fitted zoom & the bounds change with the view size
        view.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(final ComponentEvent e) {
                updateZoomState();
            }
        });
        view.addMouseListener(mouseHandler);
        view.addMouseMotionListener(mouseHandler);
        view.addMouseWheelListener(mouseHandler);
        installKeyBindings();

        setImage(image);
    }

    /** @return An action running the runnable, with a tool tip unless {@code null}. */
    static Action createAction(final String name, final String toolTip, final Runnable runnable) {
        final Action action = new AbstractAction(name) {
            @Override
            public void actionPerformed(final ActionEvent e) {
                runnable.run();
            }
        };
        action.putValue(Action.SHORT_DESCRIPTION, toolTip);
        return action;
    }

    /** Sized for the given text, so the tool bar doesn't jump while it changes. */
    private static JLabel fixedSizeLabel(final String widestText, final int alignment) {
        final JLabel label = new JLabel(widestText, alignment);
        final Dimension size = label.getPreferredSize();
        label.setPreferredSize(size);
        label.setMinimumSize(size);
        label.setMaximumSize(size);
        return label;
    }

    private void addToolBarButton(final Action action) {
        final AbstractButton button = toolBar.add(action);
        // Keep the focus in the view for the key bindings
        button.setFocusable(false);
    }

    private void installKeyBindings() {
        // Zooming: wherever the focus is in the window; the rest: in the view
        final InputMap windowMap = getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        final InputMap inputMap = getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        final ActionMap actionMap = getActionMap();
        final int ctrl = InputEvent.CTRL_DOWN_MASK;
        final int ctrlShift = ctrl | InputEvent.SHIFT_DOWN_MASK;

        bind(windowMap, actionMap, "zoomIn", zoomInAction,
                KeyStroke.getKeyStroke(KeyEvent.VK_PLUS, ctrl),
                KeyStroke.getKeyStroke(KeyEvent.VK_ADD, ctrl),
                KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, ctrl),
                KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, ctrlShift));
        bind(windowMap, actionMap, "zoomOut", zoomOutAction,
                KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, ctrl),
                KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, ctrl));
        bind(windowMap, actionMap, "zoomToFit", fitAction,
                KeyStroke.getKeyStroke(KeyEvent.VK_0, ctrl),
                KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD0, ctrl));
        bind(windowMap, actionMap, "zoomToActualSize", actualSizeAction,
                KeyStroke.getKeyStroke(KeyEvent.VK_1, ctrl),
                KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD1, ctrl));

        bind(inputMap, actionMap, "spaceDown", createAction("spaceDown", null, () -> spaceDown = true),
                KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0),
                KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, InputEvent.SHIFT_DOWN_MASK));
        bind(inputMap, actionMap, "spaceUp", createAction("spaceUp", null, () -> spaceDown = false),
                KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0, true),
                KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, InputEvent.SHIFT_DOWN_MASK, true));
        view.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(final FocusEvent e) {
                spaceDown = false; //released elsewhere
            }
        });

        bind(inputMap, actionMap, "scrollLeft",
                createAction("scrollLeft", null, () -> scrollByView(-UNIT_SCROLL, 0)),
                KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0));
        bind(inputMap, actionMap, "scrollRight",
                createAction("scrollRight", null, () -> scrollByView(UNIT_SCROLL, 0)),
                KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0));
        bind(inputMap, actionMap, "scrollUp",
                createAction("scrollUp", null, () -> scrollByView(0, -UNIT_SCROLL)),
                KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0));
        bind(inputMap, actionMap, "scrollDown",
                createAction("scrollDown", null, () -> scrollByView(0, UNIT_SCROLL)),
                KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0));
        bind(inputMap, actionMap, "scrollBlockUp",
                createAction("scrollBlockUp", null, () -> scrollByView(0, -BLOCK_SCROLL)),
                KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP, 0));
        bind(inputMap, actionMap, "scrollBlockDown",
                createAction("scrollBlockDown", null, () -> scrollByView(0, BLOCK_SCROLL)),
                KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_DOWN, 0));
    }

    private static void bind(final InputMap inputMap, final ActionMap actionMap,
            final String key, final Action action, final KeyStroke... keyStrokes) {
        for(final KeyStroke keyStroke : keyStrokes) {
            inputMap.put(keyStroke, key);
        }
        actionMap.put(key, action);
    }



    // ---- Image & layers --------------------------------------------------

    /** @return The image or {@code null}. */
    public BufferedImage getImage() {
        final Layer imageLayer = getImageLayer();
        return imageLayer!=null ? imageLayer.getImage() : null;
    }

    /**
     * Sets the image, removes all overlays (they belong to the old image) and
     * fits the image into the view.
     *
     * @param image May be {@code null}.
     */
    public void setImage(final BufferedImage image) {
        for(final Layer layer : layers) {
            layer.removePropertyChangeListener(layerListener);
        }
        layers.clear();
        if(image != null) {
            addLayer(new Layer("Image", image));
        }
        layersChanged();
        wheelRotation = 0;
        zoomToFit();
    }

    /**
     * @return The layer of the image, defining the image coordinates, e.g. to
     *         hide it or change its opacity; {@code null} if there is no image.
     */
    public Layer getImageLayer() {
        return layers.isEmpty() ? null : layers.get(0);
    }

    /**
     * Adds a layer on top of all others.
     *
     * @throws IllegalStateException If there is no image.
     * @throws IllegalArgumentException If the layer was already added.
     */
    public void addOverlay(final Layer overlay) throws IllegalStateException, IllegalArgumentException {
        Objects.requireNonNull(overlay);
        if(layers.isEmpty()) {
            throw new IllegalStateException("No image to overlay");
        }
        if(layers.contains(overlay)) {
            throw new IllegalArgumentException("Already added: " + overlay);
        }
        addLayer(overlay);
        layersChanged();
    }

    /** Removes an overlay (not the image layer); nothing if not added. */
    public void removeOverlay(final Layer overlay) {
        if(overlay == getImageLayer() || !layers.remove(overlay)) {
            return;
        }
        overlay.removePropertyChangeListener(layerListener);
        layersChanged();
    }

    /** @return All layers, bottom to top: the image layer first, then the overlays. */
    public List<Layer> getLayers() {
        return Collections.unmodifiableList(new ArrayList<>(layers));
    }

    private void addLayer(final Layer layer) {
        layers.add(layer);
        layer.addPropertyChangeListener(layerListener);
    }

    private void layerChanged(final PropertyChangeEvent e) {
        final Layer layer = (Layer)e.getSource();
        final JToggleButton button = layerButtons.get(layer);
        if(button != null) {
            button.setText(layer.getName());
            button.setSelected(layer.isVisible());
        }
        if(layer == getImageLayer() && Layer.IMAGE_PROPERTY.equals(e.getPropertyName())) {
            // The image size may have changed
            updateZoomState();
        }
        view.repaint();
    }

    /** Recreates the layer buttons, repaints. */
    private void layersChanged() {
        for(final JToggleButton button : layerButtons.values()) {
            toolBar.remove(button);
        }
        layerButtons.clear();
        int index = toolBar.getComponentIndex(layerLabel);
        for(final Layer layer : layers) {
            if(!layer.hasToggleButton()) {
                continue;
            }
            final JToggleButton button = new JToggleButton(layer.getName(), layer.isVisible());
            button.setToolTipText("Show / hide " + layer.getName());
            button.setFocusable(false);
            button.addActionListener(e -> layer.setVisible(button.isSelected()));
            toolBar.add(button, ++index);
            layerButtons.put(layer, button);
        }
        layerSeparator.setVisible(!layerButtons.isEmpty());
        layerLabel.setVisible(!layerButtons.isEmpty());
        toolBar.revalidate();
        toolBar.repaint();
        view.repaint();
    }

    private int getImageWidth() {
        final BufferedImage image = getImage();
        return image!=null ? image.getWidth() : 0;
    }

    private int getImageHeight() {
        final BufferedImage image = getImage();
        return image!=null ? image.getHeight() : 0;
    }

    private boolean hasImage() {
        return getImageWidth() > 0 && getImageHeight() > 0;
    }



    // ---- Coordinates -----------------------------------------------------

    /** @return The zoom fitting the image into the view, 1 if unknown yet. */
    private double getFitZoom() {
        if(!hasImage() || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return 1;
        }
        return Math.min((double)view.getWidth() / getImageWidth(),
                (double)view.getHeight() / getImageHeight());
    }

    private double clampZoom(final double zoom) {
        return Math.max(getMinZoom(), Math.min(getMaxZoom(), zoom));
    }

    private double getCenterX() {
        return fit ? getImageWidth() / 2.0 : centerX;
    }

    private double getCenterY() {
        return fit ? getImageHeight() / 2.0 : centerY;
    }

    /** @return The view x of the image's left edge. */
    private double getOriginX() {
        return view.getWidth() / 2.0 - getCenterX() * getZoom();
    }

    /** @return The view y of the image's top edge. */
    private double getOriginY() {
        return view.getHeight() / 2.0 - getCenterY() * getZoom();
    }

    /**
     * @param viewPoint In the coordinates of {@link #getView()}.
     * @return The image coordinates, continuous: pixel (x, y) covers
     *         [x, x+1) &times; [y, y+1). May be outside the image.
     */
    public Point2D.Double viewToImage(final Point viewPoint) {
        final double z = getZoom();
        return new Point2D.Double(
                (viewPoint.x - getOriginX()) / z,
                (viewPoint.y - getOriginY()) / z);
    }

    /**
     * @param viewPoint In the coordinates of {@link #getView()}.
     * @return The image pixel or {@code null} if outside the image.
     */
    public Point viewToPixel(final Point viewPoint) {
        if(!hasImage()) {
            return null;
        }
        final Point2D.Double p = viewToImage(viewPoint);
        final int x = (int)Math.floor(p.x);
        final int y = (int)Math.floor(p.y);
        return x >= 0 && y >= 0 && x < getImageWidth() && y < getImageHeight()
                ? new Point(x, y)
                : null;
    }



    /** @return The image pixels (partly) visible in the view, {@code null} if none or no image. */
    public Rectangle getVisiblePixels() {
        if(!hasImage() || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return null;
        }
        final Point2D.Double a = viewToImage(new Point(0, 0));
        final Point2D.Double b = viewToImage(new Point(view.getWidth(), view.getHeight()));
        final int x0 = (int)Math.max(0, Math.floor(a.x));
        final int y0 = (int)Math.max(0, Math.floor(a.y));
        final int x1 = (int)Math.min(getImageWidth(), Math.ceil(b.x));
        final int y1 = (int)Math.min(getImageHeight(), Math.ceil(b.y));
        return x0 < x1 && y0 < y1 ? new Rectangle(x0, y0, x1 - x0, y1 - y0) : null;
    }



    // ---- Navigation ------------------------------------------------------

    /** Keeps the current view, but doesn't follow the view size anymore. */
    private void leaveFit() {
        if(fit) {
            zoom = getZoom();
            centerX = getCenterX();
            centerY = getCenterY();
            fit = false;
        }
    }

    /** Shows the image point at the center of the view, clamped to the image. */
    private void setCenter(final double x, final double y) {
        centerX = Math.max(0, Math.min(getImageWidth(), x));
        centerY = Math.max(0, Math.min(getImageHeight(), y));
        view.repaint();
    }

    /** Moves the view (not the image) by the given view pixels. */
    private void scrollBy(final double dx, final double dy) {
        if(!hasImage()) {
            return;
        }
        leaveFit();
        final double z = getZoom();
        setCenter(centerX + dx / z, centerY + dy / z);
    }

    /** Moves the view by parts of its size. */
    private void scrollByView(final double fractionX, final double fractionY) {
        scrollBy(fractionX * view.getWidth(), fractionY * view.getHeight());
    }

    /**
     * Changes the zoom while keeping the image point under the anchor at the
     * same position in the view.
     *
     * @param newZoom The new zoom factor, clamped when used.
     * @param anchor Point in view coordinates or {@code null} for the center.
     */
    private void zoomTo(final double newZoom, final Point anchor) {
        if(!hasImage()) {
            return;
        }
        // Nothing changes, e.g. zooming out at the minimum: stays fitted, if
        // it was. Unless not shown yet: the bounds aren't known, keep the request.
        final boolean sized = view.getWidth() > 0 && view.getHeight() > 0;
        if(sized && clampZoom(newZoom) == getZoom()) {
            return;
        }

        final double ax = anchor!=null ? anchor.x : view.getWidth() / 2.0;
        final double ay = anchor!=null ? anchor.y : view.getHeight() / 2.0;
        final double oldZoom = getZoom();
        final double imageX = (ax - getOriginX()) / oldZoom;
        final double imageY = (ay - getOriginY()) / oldZoom;

        leaveFit();
        // Unclamped: e.g. set before the panel is shown and the bounds are known
        zoom = newZoom;
        final double z = getZoom();
        setCenter(imageX + (view.getWidth() / 2.0 - ax) / z,
                imageY + (view.getHeight() / 2.0 - ay) / z);
        updateZoomState();
    }

    /** @return The next zoom level above (steps &gt; 0) or below (steps &lt; 0) the given zoom. */
    private static double stepZoom(final double zoom, final int steps) {
        double result = zoom;
        for(int i=0; i<Math.abs(steps); i++) {
            result = steps > 0 ? nextZoomLevel(result) : previousZoomLevel(result);
        }
        return result;
    }

    private static double nextZoomLevel(final double zoom) {
        for(final double level : ZOOM_LEVELS) {
            if(level > zoom * (1 + ZOOM_EPSILON)) {
                return level;
            }
        }
        return zoom * 2;
    }

    private static double previousZoomLevel(final double zoom) {
        for(int i=ZOOM_LEVELS.length-1; i>=0; i--) {
            if(ZOOM_LEVELS[i] < zoom * (1 - ZOOM_EPSILON)) {
                return ZOOM_LEVELS[i];
            }
        }
        return zoom / 2;
    }

    private static String formatZoom(final double zoom) {
        final double percent = zoom * 100;
        return Math.abs(percent - Math.rint(percent)) < 0.05
                ? String.format(Locale.ROOT, "%.0f%%", percent)
                : String.format(Locale.ROOT, "%.1f%%", percent);
    }

    /** Updates the zoom label and the actions. */
    private void updateZoomState() {
        final boolean hasImage = hasImage();
        final double currentZoom = getZoom();

        zoomLabel.setText(hasImage ? formatZoom(currentZoom) : "");
        zoomInAction.setEnabled(hasImage && currentZoom < getMaxZoom() * (1 - ZOOM_EPSILON));
        zoomOutAction.setEnabled(hasImage && currentZoom > getMinZoom() * (1 + ZOOM_EPSILON));
        actualSizeAction.setEnabled(hasImage);
        fitAction.setEnabled(hasImage);
        view.repaint();
    }

    private void updatePositionLabel(final Point viewPoint) {
        final Point pixel = viewPoint!=null ? viewToPixel(viewPoint) : null;
        if(pixel == null) {
            positionLabel.setText("");
            return;
        }
        positionLabel.setText(String.format(Locale.ROOT, "x %d, y %d  #%06X",
                pixel.x, pixel.y, getImage().getRGB(pixel.x, pixel.y) & 0xFFFFFF));
    }



    /**
     * @return The effective zoom factor (also when fitted), 1 = 100%, always
     *         within [{@link #getMinZoom()}, {@link #getMaxZoom()}].
     */
    public double getZoom() {
        return fit ? getFitZoom() : clampZoom(zoom);
    }

    /**
     * Sets the zoom factor, keeping the center of the view.
     *
     * @param zoom The zoom factor, 1 = 100%, clamped to
     *        [{@link #getMinZoom()}, {@link #getMaxZoom()}].
     * @throws IllegalArgumentException If the zoom isn't positive.
     */
    public void setZoom(final double zoom) throws IllegalArgumentException {
        if(!(zoom > 0)) {
            throw new IllegalArgumentException("Zoom must be positive: " + zoom);
        }
        zoomTo(zoom, null);
    }

    /** @return The smaller of 100% and fitting the image into the view. */
    public double getMinZoom() {
        return Math.min(1, getFitZoom());
    }

    /**
     * @return The larger of {@link #MAX_ZOOM} and fitting the image into the
     *         view, but the zoomed image at most {@link #MAX_DRAW_LENGTH}
     *         pixels long (huge images). Depends on the image & view size.
     */
    public double getMaxZoom() {
        final double maxZoom = Math.max(MAX_ZOOM, getFitZoom());
        if(!hasImage()) {
            return maxZoom;
        }
        final double longestZoom = (double)MAX_DRAW_LENGTH
                / Math.max(getImageWidth(), getImageHeight());
        // Never below the minimum: getZoom() clamps to [min, max]
        return Math.max(getMinZoom(), Math.min(maxZoom, longestZoom));
    }

    public void zoomIn() {
        zoomTo(nextZoomLevel(getZoom()), null);
    }

    public void zoomOut() {
        zoomTo(previousZoomLevel(getZoom()), null);
    }

    public void zoomToActualSize() {
        zoomTo(1, null);
    }

    /** Fits the image into the view, centered, following the view size. */
    public void zoomToFit() {
        fit = true;
        updateZoomState();
    }

    /**
     * Shows the image point at the center of the view, keeping the zoom.
     *
     * @param x In image coordinates, clamped to the image.
     * @param y In image coordinates, clamped to the image.
     */
    public void centerOn(final double x, final double y) {
        if(!hasImage()) {
            return;
        }
        leaveFit();
        setCenter(x, y);
    }

    /** Moves the tool bar below the image, e.g. if there are tools above it. */
    public void setToolBarBelow() {
        add(toolBar, BorderLayout.SOUTH);
    }

    /**
     * @param leftDragPans If dragging with the left mouse button pans;
     *        {@code false} leaves it to a tool listening on
     *        {@link #getView()}, the middle button still pans.
     */
    public void setLeftDragPans(final boolean leftDragPans) {
        this.leftDragPans = leftDragPans;
    }

    /**
     * @return The component showing the layers, e.g. for mouse listeners;
     *         convert with {@link #viewToImage(Point)}.
     */
    public JComponent getView() {
        return view;
    }



    /** Paints all layers through one transform. */
    private final class View extends JComponent {

        View() {
            setOpaque(true);
            // Focusable, so the key bindings work
            setFocusable(true);
        }

        /** With Space held, left drags pan: the tools listening don't get them. */
        @Override
        protected void processMouseEvent(final MouseEvent e) {
            if(spaceDown && e.getID() == MouseEvent.MOUSE_PRESSED && SwingUtilities.isLeftMouseButton(e)) {
                mouseHandler.mousePressed(e);
            } else {
                super.processMouseEvent(e);
            }
        }

        /** The natural image size, e.g. for pack(). */
        @Override
        public Dimension getPreferredSize() {
            if(isPreferredSizeSet()) {
                return super.getPreferredSize();
            }
            return new Dimension(Math.max(200, getImageWidth()), Math.max(200, getImageHeight()));
        }

        @Override
        protected void paintComponent(final Graphics g) {
            final Graphics2D g2 = (Graphics2D)g.create();
            try {
                g2.setColor(OUTSIDE_COLOR);
                g2.fillRect(0, 0, getWidth(), getHeight());
                if(!hasImage()) {
                    g2.setColor(Color.LIGHT_GRAY);
                    final FontMetrics metrics = g2.getFontMetrics();
                    g2.drawString(NO_IMAGE_TEXT,
                            (getWidth() - metrics.stringWidth(NO_IMAGE_TEXT)) / 2,
                            (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
                    return;
                }

                final double z = getZoom();
                final double originX = getOriginX();
                final double originY = getOriginY();

                // Visible image pixels, from the clip (in view coordinates)
                Rectangle clip = g2.getClipBounds();
                if(clip == null) {
                    clip = new Rectangle(getWidth(), getHeight());
                }
                final int x0 = Math.max(0, (int)Math.floor((clip.x - originX) / z));
                final int y0 = Math.max(0, (int)Math.floor((clip.y - originY) / z));
                final int x1 = Math.min(getImageWidth(), (int)Math.ceil((clip.x + clip.width - originX) / z));
                final int y1 = Math.min(getImageHeight(), (int)Math.ceil((clip.y + clip.height - originY) / z));
                if(x0 >= x1 || y0 >= y1) {
                    return;
                }
                final Rectangle region = new Rectangle(x0, y0, x1 - x0, y1 - y0);

                // From here on in image coordinates: every layer is mapped
                // identically, so they line up pixel by pixel
                g2.translate(originX, originY);
                g2.scale(z, z);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                        RenderingHints.VALUE_RENDER_SPEED);

                // As an image: filled, its edges are rounded differently than the layers'
                g2.drawImage(CANVAS, x0, y0, x1, y1, 0, 0, 1, 1, null);

                for(final Layer layer : layers) {
                    if(!layer.isVisible() || layer.getOpacity() <= 0) {
                        continue;
                    }
                    final Graphics2D layerGraphics = (Graphics2D)g2.create();
                    try {
                        if(layer.getOpacity() < 1) {
                            layerGraphics.setComposite(AlphaComposite.SrcOver.derive(layer.getOpacity()));
                        }
                        layer.paint(layerGraphics, region, z);
                    } finally {
                        layerGraphics.dispose();
                    }
                }
            } finally {
                g2.dispose();
            }
        }
    }



    private final class MouseHandler extends MouseAdapter {

        /** While panning: the last mouse position, in screen coordinates. */
        private Point lastOnScreen;
        /** The button panning. */
        private int panButton;
        /** The cursor before panning (e.g. a tool's), restored afterwards. */
        private Cursor cursorBeforePan;

        @Override
        public void mousePressed(final MouseEvent e) {
            view.requestFocusInWindow();
            if(lastOnScreen == null && (SwingUtilities.isMiddleMouseButton(e)
                    || (leftDragPans || spaceDown) && SwingUtilities.isLeftMouseButton(e))) {
                // Screen coordinates: unaffected by the view moving while dragging
                lastOnScreen = e.getLocationOnScreen();
                panButton = e.getButton();
                cursorBeforePan = view.isCursorSet() ? view.getCursor() : null;
                view.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            }
        }

        @Override
        public void mouseDragged(final MouseEvent e) {
            if(lastOnScreen != null) {
                final Point now = e.getLocationOnScreen();
                // Dragging moves the image, so the view the other way
                scrollBy(lastOnScreen.x - now.x, lastOnScreen.y - now.y);
                lastOnScreen = now;
            }
            updatePositionLabel(e.getPoint());
        }

        @Override
        public void mouseReleased(final MouseEvent e) {
            if(lastOnScreen != null && e.getButton() == panButton) {
                lastOnScreen = null;
                view.setCursor(cursorBeforePan);
                cursorBeforePan = null;
            }
        }

        @Override
        public void mouseMoved(final MouseEvent e) {
            updatePositionLabel(e.getPoint());
        }

        @Override
        public void mouseExited(final MouseEvent e) {
            updatePositionLabel(null);
        }

        /** Plain: zoom around the mouse cursor. Shift: scroll horizontally, Ctrl: vertically. */
        @Override
        public void mouseWheelMoved(final MouseWheelEvent e) {
            e.consume();
            if(!hasImage()) {
                return;
            }
            final double rotation = e.getPreciseWheelRotation();
            if(!Double.isFinite(rotation)) {
                // NaN would stick in the sum (or the view center) and break
                // zooming (or scrolling) for good
                return;
            }

            if(e.isShiftDown() || e.isControlDown()) {
                // As many units as the platform's wheel setting (default 3 lines)
                final double units = Math.max(-MAX_WHEEL_STEPS, Math.min(MAX_WHEEL_STEPS,
                        rotation * e.getScrollAmount() / 3.0));
                if(e.isShiftDown()) {
                    scrollByView(units * UNIT_SCROLL, 0);
                } else {
                    scrollByView(0, units * UNIT_SCROLL);
                }
                updatePositionLabel(e.getPoint());
                return;
            }

            wheelRotation += rotation;
            // Whole steps (towards zero), the fraction stays for the next event
            final double wholeSteps = wheelRotation < 0 ? Math.ceil(wheelRotation) : Math.floor(wheelRotation);
            wheelRotation -= wholeSteps;
            final int steps = (int)Math.max(-MAX_WHEEL_STEPS, Math.min(MAX_WHEEL_STEPS, wholeSteps));
            if(steps == 0) {
                return;
            }
            // Rotating away from the user (negative) zooms in
            zoomTo(stepZoom(getZoom(), -steps), e.getPoint());
            updatePositionLabel(e.getPoint());
        }
    }
}
