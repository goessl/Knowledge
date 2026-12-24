package knowledge.ink;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.IntFunction;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import knowledge.Help;
import knowledge.ink.BinarizationSettings.Method;



/**
 * Modal dialog detecting the ink of one region of an image on its own, e.g.
 * around a word: the histogram and the cutoff are of this region only. It's
 * a rectangle or drawn with the lasso: then what is outside the outline is
 * cut away, it isn't shown and its ink stays as it is.
 *
 * <p>Methods: one cutoff; two cutoffs, where fainter ink counts only if
 * connected to certain ink (keeps hairlines, drops faint specks); adaptive
 * (Sauvola), a cutoff per pixel from its surroundings. What is thresholded:
 * a channel of the image, or the distance to ink colors picked from it with
 * an eyedropper (e.g. brown ink apart from blue printed ruling).</p>
 *
 * <p>Shows the region with the resulting ink as a live overlay. On OK the
 * region's result replaces that region of the target bitmap; on Cancel
 * nothing changes.</p>
 */
public class BinarizeDialog extends JDialog {

    /** Milliseconds the parameters have to rest before the slower methods recompute the preview. */
    public static final int PREVIEW_DELAY = 60;
    /** Item of the channel box: threshold the distance to the ink colors. */
    private static final String INK_COLORS_ITEM = "Ink colors";
    /** Side of the square averaged by the eyedropper, in image pixels. */
    private static final int PICK_SIZE = 3;
    private static final Color INK_COLOR = InkLayer.SELECTED_COLOR;

    private final Rectangle region;
    /** Which pixels of the rectangle belong to the region, of its size. */
    private final Bitmap selected;
    private final BufferedImage part;
    /** Of the image's size: only the region is changed, on OK. */
    private final Bitmap target;
    private final BinarizationSettings settings;
    private final Thresholder thresholder;
    /** The region's ink, shown live; pasted into the target on OK. */
    private final Bitmap preview;
    private final Layer previewLayer;
    private final Timer previewTimer;

    private final LayeredImagePanel viewer;
    private final JComboBox<Method> methodComboBox;
    private final JComboBox<Object> channelComboBox;
    private final JPanel colorsPanel;
    private final JPanel inkSwatches;
    private final JPanel otherSwatches;
    private final JToggleButton pickInkButton;
    private final JToggleButton pickOtherButton;
    private final JCheckBox brightCheckBox;
    private final JCheckBox logCheckBox;
    private final HistogramPanel histogramPanel;
    private final JPanel cutoffRow;
    private final JLabel cutoffLabel;
    private final JLabel strongLabel;
    private final JSpinner strongSpinner;
    private final JSpinner cutoffSpinner;
    private final JPanel adaptiveRow;
    private final JSpinner windowSpinner;
    private final JSpinner sensitivitySpinner;
    private final JLabel countLabel;
    private final JSlider opacitySlider;

    /** The picked colors, {@code null} until ink colors were chosen. */
    private InkColors inkColors;
    /** While the controls are synchronized: their events aren't the user's. */
    private boolean updating = false;
    private boolean confirmed = false;



    /**
     * Reads the region of the image.
     *
     * @param image The whole image.
     * @param region Within the image: the rectangle around what is selected.
     * @param selected Its pixels that are selected, of the region's size.
     * @param target Of the image's size; only the region is changed, on OK.
     * @param settings Initial choices; updated on OK.
     * @param what Whose ink it is, for the title, e.g. "forename of #1 Person".
     * @throws IllegalArgumentException If the region isn't within the image,
     *         or the target isn't of the image's size.
     */
    public BinarizeDialog(final Window owner, final BufferedImage image, final Rectangle region,
            final Bitmap selected, final Bitmap target, final BinarizationSettings settings, final String what)
            throws IllegalArgumentException {
        super(owner, String.format(Locale.ROOT, "Ink of %s: detect in %d × %d px", what, region.width, region.height),
                ModalityType.APPLICATION_MODAL);
        if(region.isEmpty() || !new Rectangle(image.getWidth(), image.getHeight()).contains(region)) {
            throw new IllegalArgumentException("Region " + region + " not within the image "
                    + image.getWidth() + "x" + image.getHeight());
        }
        if(target.getWidth() != image.getWidth() || target.getHeight() != image.getHeight()) {
            throw new IllegalArgumentException("The target isn't of the image's size");
        }
        this.region = new Rectangle(region);
        this.selected = Objects.requireNonNull(selected);
        this.target = target;
        this.settings = Objects.requireNonNull(settings);
        inkColors = settings.getInkColors();

        // Shares the pixels, only read
        part = image.getSubimage(region.x, region.y, region.width, region.height);
        if(settings.isUseInkColors() && inkColors == null) {
            inkColors = InkColors.estimate(part, selected);
        }
        thresholder = new Thresholder(part, selected, settings.isUseInkColors() ? inkColors : settings.getChannel());
        preview = new Bitmap(region.width, region.height);
        previewLayer = new Layer("Ink", preview.createImage(INK_COLOR));
        previewLayer.setOpacity(settings.getOpacity());
        previewTimer = new Timer(PREVIEW_DELAY, e -> computePreview());
        previewTimer.setRepeats(false);

        viewer = new LayeredImagePanel(part);
        // What the lasso leaves out looks like nothing: as around the image
        final Bitmap outside = selected.copy();
        outside.invert();
        viewer.addOverlay(new Layer("Outside", outside.createImage(LayeredImagePanel.OUTSIDE_COLOR)) {
            @Override
            protected boolean hasToggleButton() {
                return false;
            }
        });
        viewer.addOverlay(previewLayer);
        final MouseAdapter eyedropper = new MouseAdapter() {
            @Override
            public void mousePressed(final MouseEvent e) {
                if(SwingUtilities.isLeftMouseButton(e) && isPicking()) {
                    pick(viewer.viewToPixel(e.getPoint()));
                }
            }
        };
        viewer.getView().addMouseListener(eyedropper);

        // Controls
        methodComboBox = new JComboBox<>(Method.values());
        methodComboBox.setSelectedItem(settings.getMethod());
        methodComboBox.setToolTipText("<html>One cutoff: the same for the whole region.<br>"
                + "Two cutoffs: the strong one finds certain ink, the weak one adds fainter ink only where it's "
                + "connected to it:<br>keeps faint hairlines, drops faint specks & bleed-through.<br>"
                + "Adaptive: a cutoff per pixel from the paper around it, for uneven paper & light.</html>");
        methodComboBox.addActionListener(e -> methodChanged());

        histogramPanel = new HistogramPanel();
        histogramPanel.setBorder(BorderFactory.createLineBorder(Color.LIGHT_GRAY));
        histogramPanel.setLogScale(settings.isLogScale());
        histogramPanel.setForegroundColor(new Color(INK_COLOR.getRed(), INK_COLOR.getGreen(), INK_COLOR.getBlue(), 40));
        histogramPanel.addPropertyChangeListener(HistogramPanel.CUTOFF_PROPERTY, e -> {
            if(!updating) {
                setCutoffs(histogramPanel.getSecondCutoff(), histogramPanel.getCutoff());
            }
        });
        histogramPanel.addPropertyChangeListener(HistogramPanel.SECOND_CUTOFF_PROPERTY, e -> {
            if(!updating && histogramPanel.getSecondCutoff() >= 0) {
                setCutoffs(histogramPanel.getSecondCutoff(), histogramPanel.getCutoff());
            }
        });

        channelComboBox = new JComboBox<>();
        for(final Channel c : Channel.values()) {
            channelComboBox.addItem(c);
        }
        channelComboBox.addItem(INK_COLORS_ITEM);
        channelComboBox.setSelectedItem(settings.isUseInkColors() ? INK_COLORS_ITEM : settings.getChannel());
        channelComboBox.setToolTipText("What is thresholded: a channel of the image, "
                + "or the distance to ink colors picked from it");
        channelComboBox.addActionListener(e -> sourceChanged());

        inkSwatches = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
        otherSwatches = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
        pickInkButton = new JToggleButton("Pick");
        pickInkButton.setToolTipText("Then click ink in the image: its color is added to the ink colors");
        pickOtherButton = new JToggleButton("Pick");
        pickOtherButton.setToolTipText("Then click paper, printed ruling or a stain in the image: "
                + "its color is added to what isn't ink");
        pickInkButton.addActionListener(e -> pickingChanged(pickInkButton));
        pickOtherButton.addActionListener(e -> pickingChanged(pickOtherButton));
        final JButton estimateButton = new JButton("Reset");
        estimateButton.setToolTipText("Estimate one ink & one paper color from this region again");
        estimateButton.addActionListener(e -> setInkColors(InkColors.estimate(part, selected)));
        colorsPanel = new JPanel();
        colorsPanel.setLayout(new BoxLayout(colorsPanel, BoxLayout.Y_AXIS));
        colorsPanel.add(row(fixedLabel("Ink"), inkSwatches, pickInkButton));
        colorsPanel.add(row(fixedLabel("Not ink"), otherSwatches, pickOtherButton));
        colorsPanel.add(row(new JLabel("Click a color to remove it."), estimateButton));
        colorsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);

        brightCheckBox = new JCheckBox("Ink is brighter", settings.isBrightForeground());
        brightCheckBox.setToolTipText("Ink are the values from the cutoff up (e.g. light ink on dark ground)");
        brightCheckBox.addActionListener(e -> {
            histogramPanel.setBrightForeground(isBright());
            applyAuto();
        });

        logCheckBox = new JCheckBox("Log scale", settings.isLogScale());
        logCheckBox.setToolTipText("Logarithmic counts: the small ink peak stays visible beside the paper");
        logCheckBox.addActionListener(e -> histogramPanel.setLogScale(logCheckBox.isSelected()));

        cutoffSpinner = new JSpinner(new SpinnerNumberModel(128, 0, HistogramPanel.BINS, 1));
        cutoffSpinner.addChangeListener(e -> {
            if(!updating) {
                setCutoffs(histogramPanel.getSecondCutoff(), (Integer)cutoffSpinner.getValue());
            }
        });
        strongSpinner = new JSpinner(new SpinnerNumberModel(128, 0, HistogramPanel.BINS, 1));
        strongSpinner.setToolTipText("Certain ink: the dashed line in the histogram");
        strongSpinner.addChangeListener(e -> {
            if(!updating) {
                setCutoffs((Integer)strongSpinner.getValue(), histogramPanel.getCutoff());
            }
        });
        cutoffLabel = new JLabel("Cutoff");
        strongLabel = new JLabel("Strong");

        final JButton otsuButton = new JButton("Auto (Otsu)");
        otsuButton.setToolTipText("Cutoff separating this region's histogram best into two classes "
                + "(with two cutoffs: the strong one; the weak one keeps its distance)");
        otsuButton.addActionListener(e -> applyAuto());
        cutoffRow = row(strongLabel, strongSpinner, cutoffLabel, cutoffSpinner, otsuButton);

        windowSpinner = new JSpinner(new SpinnerNumberModel(settings.getWindow(),
                BinarizationSettings.MIN_WINDOW, BinarizationSettings.MAX_WINDOW, 2));
        windowSpinner.setToolTipText("Width & height of the surroundings in pixels: about two to three letter heights");
        windowSpinner.addChangeListener(e -> updatePreview());
        sensitivitySpinner = new JSpinner(new SpinnerNumberModel(settings.getSensitivity(),
                BinarizationSettings.MIN_SENSITIVITY, BinarizationSettings.MAX_SENSITIVITY, 0.01));
        sensitivitySpinner.setEditor(new JSpinner.NumberEditor(sensitivitySpinner, "0.00"));
        sensitivitySpinner.setToolTipText("Sauvola's k: larger keeps less ink (less noise, thinner strokes)");
        sensitivitySpinner.addChangeListener(e -> updatePreview());
        adaptiveRow = row(new JLabel("Window"), windowSpinner, new JLabel("px   k"), sensitivitySpinner);

        countLabel = new JLabel();

        opacitySlider = new JSlider(0, 100, Math.round(settings.getOpacity() * 100));
        opacitySlider.setToolTipText("Opacity of the ink shown over the image");
        opacitySlider.setPreferredSize(new Dimension(160, opacitySlider.getPreferredSize().height));
        opacitySlider.addChangeListener(e -> previewLayer.setOpacity(opacitySlider.getValue() / 100f));

        final JButton okButton = new JButton("OK");
        okButton.setToolTipText("Take this region's ink, replacing what was marked in it (Enter)");
        okButton.addActionListener(e -> confirm());
        final JButton cancelButton = new JButton("Cancel");
        cancelButton.setToolTipText("Discard (Escape)");
        cancelButton.addActionListener(e -> dispose());

        // Layout: the region left, controls right
        final JPanel controls = new JPanel();
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.add(row(fixedLabel("Method"), methodComboBox));
        controls.add(row(fixedLabel("Values"), channelComboBox));
        controls.add(colorsPanel);
        controls.add(row(brightCheckBox, logCheckBox));
        histogramPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        histogramPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 240));
        controls.add(histogramPanel);
        controls.add(cutoffRow);
        controls.add(adaptiveRow);
        controls.add(row(countLabel));
        controls.add(Box.createVerticalStrut(8));
        controls.add(row(new JLabel("Overlay"), opacitySlider));
        controls.add(Box.createVerticalGlue());

        final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(Help.button(Help.Topic.INK));
        buttons.add(okButton);
        buttons.add(cancelButton);

        final JPanel east = new JPanel(new BorderLayout());
        east.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        east.add(controls, BorderLayout.CENTER);
        east.add(buttons, BorderLayout.SOUTH);

        final JPanel content = new JPanel(new BorderLayout());
        content.add(viewer, BorderLayout.CENTER);
        content.add(east, BorderLayout.EAST);
        setContentPane(content);

        getRootPane().setDefaultButton(okButton);
        Help.install(getRootPane(), Help.Topic.INK);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancel");
        getRootPane().getActionMap().put("cancel", new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                if(isPicking()) {
                    pickInkButton.setSelected(false);
                    pickOtherButton.setSelected(false);
                    pickingChanged(null);
                } else {
                    dispose();
                }
            }
        });
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        updateSourceControls();
        showHistogram();
        updateMethodControls();
        applyAuto();

        // Large: the ink is to be inspected closely
        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize((int)(screen.width * 80L / 100), (int)(screen.height * 80L / 100));
        setLocationRelativeTo(owner);
    }

    private static JPanel row(final Component... components) {
        final JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        for(final Component component : components) {
            row.add(component);
        }
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    /** @return A label of the same width for every row's caption. */
    private static JLabel fixedLabel(final String text) {
        final JLabel label = new JLabel(text);
        label.setPreferredSize(new Dimension(Math.max(label.getPreferredSize().width,
                new JLabel("Not ink").getPreferredSize().width + 4), label.getPreferredSize().height));
        return label;
    }



    /** @return If OK was chosen. */
    public boolean isConfirmed() {
        return confirmed;
    }

    private Method getMethod() {
        return (Method)methodComboBox.getSelectedItem();
    }

    private boolean isInkColors() {
        return INK_COLORS_ITEM.equals(channelComboBox.getSelectedItem());
    }

    /** @return If ink is at the bright end of the values; never for ink colors (ink is 0). */
    private boolean isBright() {
        return brightCheckBox.isSelected() && !isInkColors();
    }

    private ValueSource getSource() {
        return isInkColors() ? inkColors : (Channel)channelComboBox.getSelectedItem();
    }

    private void confirm() {
        if(previewTimer.isRunning()) {
            computePreview();
        }
        settings.setMethod(getMethod());
        if(getMethod() == Method.HYSTERESIS) {
            settings.setHysteresisGap(Math.abs(histogramPanel.getCutoff() - histogramPanel.getSecondCutoff()));
        }
        settings.setWindow((Integer)windowSpinner.getValue());
        settings.setSensitivity((Double)sensitivitySpinner.getValue());
        if(!isInkColors()) {
            settings.setChannel((Channel)channelComboBox.getSelectedItem());
        }
        settings.setUseInkColors(isInkColors());
        if(inkColors != null) {
            settings.setInkColors(inkColors);
        }
        settings.setBrightForeground(brightCheckBox.isSelected());
        settings.setLogScale(logCheckBox.isSelected());
        settings.setOpacity(previewLayer.getOpacity());
        final Bitmap result = target.crop(region);
        result.andNot(selected);
        result.or(preview);
        target.paste(result, region.x, region.y);
        confirmed = true;
        dispose();
    }

    /**
     * Synchronizes the controls and recomputes the preview.
     *
     * @param strong The strong cutoff with two cutoffs, else ignored.
     * @param cutoff The cutoff; with two cutoffs the weak one.
     */
    private void setCutoffs(final int strong, final int cutoff) {
        updating = true;
        try {
            histogramPanel.setCutoff(cutoff);
            cutoffSpinner.setValue(histogramPanel.getCutoff());
            if(getMethod() == Method.HYSTERESIS) {
                histogramPanel.setSecondCutoff(Math.max(0, strong));
                strongSpinner.setValue(histogramPanel.getSecondCutoff());
            } else {
                histogramPanel.setSecondCutoff(-1);
            }
        } finally {
            updating = false;
        }
        updatePreview();
    }

    /** Otsu's cutoff; with two cutoffs that's the strong one, the weak one keeps its distance. */
    private void applyAuto() {
        final int strong = Thresholder.otsu(thresholder.getHistogram());
        final int gap = settings.getHysteresisGap();
        setCutoffs(strong, getMethod() == Method.HYSTERESIS ? (isBright() ? strong - gap : strong + gap) : strong);
    }

    private void methodChanged() {
        updateMethodControls();
        applyAuto();
    }

    private void updateMethodControls() {
        final Method method = getMethod();
        final boolean two = method == Method.HYSTERESIS;
        strongLabel.setVisible(two);
        strongSpinner.setVisible(two);
        cutoffLabel.setText(two ? "Weak" : "Cutoff");
        cutoffSpinner.setToolTipText(two ? "Fainter ink, kept where connected to certain ink: the solid line"
                : "Ink are the values below the cutoff (from it up if ink is brighter): 0 none, 256 all");
        cutoffRow.setVisible(method != Method.ADAPTIVE);
        adaptiveRow.setVisible(method == Method.ADAPTIVE);
        histogramPanel.setCutoffEnabled(method != Method.ADAPTIVE);
        histogramPanel.setToolTipText(method == Method.ADAPTIVE ? "" : null);
        // Rows changed their size
        cutoffRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, cutoffRow.getPreferredSize().height));
        revalidate();
    }

    private void sourceChanged() {
        if(isInkColors() && inkColors == null) {
            inkColors = InkColors.estimate(part, selected);
        }
        updateSourceControls();
        readSource();
    }

    /** Reads the values of the current source, shows their histogram, applies Otsu. */
    private void readSource() {
        final Cursor cursor = getCursor();
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            thresholder.setSource(getSource());
        } finally {
            setCursor(cursor);
        }
        showHistogram();
        applyAuto();
    }

    private void updateSourceControls() {
        final boolean colors = isInkColors();
        colorsPanel.setVisible(colors);
        brightCheckBox.setEnabled(!colors);
        histogramPanel.setBrightForeground(isBright());
        if(!colors) {
            pickInkButton.setSelected(false);
            pickOtherButton.setSelected(false);
            pickingChanged(null);
        } else {
            showSwatches();
        }
        revalidate();
    }

    private void showHistogram() {
        histogramPanel.setHistogram(thresholder.getHistogram());
        histogramPanel.setBarColor(isInkColors() ? new Color(0x806040) : ((Channel)getSource()).color);
    }

    /** Recomputes the preview: at once with one cutoff, else once the parameters rest. */
    private void updatePreview() {
        if(getMethod() == Method.CUTOFF) {
            previewTimer.stop();
            computePreview();
        } else {
            previewTimer.restart();
        }
    }

    private void computePreview() {
        previewTimer.stop();
        final Cursor cursor = getCursor();
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            switch(getMethod()) {
                case HYSTERESIS:
                    thresholder.hysteresis(histogramPanel.getSecondCutoff(), histogramPanel.getCutoff(), isBright(),
                            preview);
                    break;
                case ADAPTIVE:
                    thresholder.adaptive((Integer)windowSpinner.getValue(), (Double)sensitivitySpinner.getValue(),
                            isBright(), preview);
                    break;
                default:
                    thresholder.threshold(histogramPanel.getCutoff(), isBright(), preview);
                    break;
            }
        } finally {
            setCursor(cursor);
        }
        previewLayer.contentChanged();

        final long ink = preview.count();
        countLabel.setText(String.format(Locale.ROOT, "Ink: %,d px (%.1f %% of the region)",
                ink, 100.0 * ink / selected.count()));
    }



    private boolean isPicking() {
        return pickInkButton.isSelected() || pickOtherButton.isSelected();
    }

    /** @param selected The pick button just selected or deselected, {@code null} if none. */
    private void pickingChanged(final JToggleButton selected) {
        if(selected == pickInkButton && pickInkButton.isSelected()) {
            pickOtherButton.setSelected(false);
        } else if(selected == pickOtherButton && pickOtherButton.isSelected()) {
            pickInkButton.setSelected(false);
        }
        final boolean picking = isPicking();
        viewer.setLeftDragPans(!picking);
        viewer.getView().setCursor(picking ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : null);
    }

    /** Adds the mean color around the pixel to the colors of the selected pick button. */
    private void pick(final Point pixel) {
        if(pixel == null || !selected.get(pixel.x, pixel.y)) {
            return;
        }
        final int x0 = Math.max(0, pixel.x - PICK_SIZE / 2);
        final int y0 = Math.max(0, pixel.y - PICK_SIZE / 2);
        final int x1 = Math.min(part.getWidth() - 1, pixel.x + PICK_SIZE / 2);
        final int y1 = Math.min(part.getHeight() - 1, pixel.y + PICK_SIZE / 2);
        if(x0 > x1 || y0 > y1) {
            return;
        }
        long r = 0, g = 0, b = 0;
        int n = 0;
        for(int y=y0; y<=y1; y++) {
            for(int x=x0; x<=x1; x++) {
                if(!selected.get(x, y)) {
                    continue;
                }
                final int argb = part.getRGB(x, y);
                r += (argb >> 16) & 0xFF;
                g += (argb >> 8) & 0xFF;
                b += argb & 0xFF;
                n++;
            }
        }
        final Color color = new Color((int)(r / n), (int)(g / n), (int)(b / n));
        final boolean ink = pickInkButton.isSelected();
        pickInkButton.setSelected(false);
        pickOtherButton.setSelected(false);
        pickingChanged(null);
        setInkColors(ink ? inkColors.withInk(color) : inkColors.withOther(color));
    }

    private void setInkColors(final InkColors colors) {
        inkColors = colors;
        showSwatches();
        readSource();
    }

    private void showSwatches() {
        fillSwatches(inkSwatches, inkColors.getInk(), inkColors::withoutInk);
        fillSwatches(otherSwatches, inkColors.getOther(), inkColors::withoutOther);
        colorsPanel.revalidate();
        colorsPanel.repaint();
    }

    private void fillSwatches(final JPanel panel, final List<Color> colors, final IntFunction<InkColors> without) {
        panel.removeAll();
        for(int i=0; i<colors.size(); i++) {
            final int index = i;
            final Color c = colors.get(i);
            final JButton swatch = new JButton(new SwatchIcon(c));
            swatch.setMargin(new Insets(1, 1, 1, 1));
            swatch.setToolTipText(String.format(Locale.ROOT, "#%06X%s", c.getRGB() & 0xFFFFFF,
                    colors.size() > 1 ? ": click to remove" : ""));
            swatch.setEnabled(colors.size() > 1);
            swatch.addActionListener(e -> setInkColors(without.apply(index)));
            panel.add(swatch);
        }
    }



    /** A filled square with a gray border. */
    private static final class SwatchIcon implements Icon {

        private static final int SIZE = 14;
        private final Color color;

        SwatchIcon(final Color color) {
            this.color = color;
        }

        @Override
        public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
            g.setColor(color);
            g.fillRect(x, y, SIZE, SIZE);
            g.setColor(Color.GRAY);
            g.drawRect(x, y, SIZE - 1, SIZE - 1);
        }

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }
    }
}
