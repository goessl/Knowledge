package knowledge.ink;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.beans.PropertyChangeListener;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Locale;
import java.util.Objects;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import knowledge.Help;



/**
 * Non-modal dialog verifying a bitmap: the histogram of its connected
 * regions' sizes (1 px, 2 px, &hellip;, &ge; 256 px), e.g. to find single
 * pixel regions caused by noise, and to remove them. Or the same for the
 * holes in the ink (paper enclosed by it, 4-connected; paper reaching the
 * edge of the image isn't a hole), e.g. to fill the small gaps inside thick
 * strokes.
 *
 * <p>Regions up to the size chosen in the histogram are marked with circles
 * in the viewer (visible at any zoom, unlike the pixels themselves). They
 * can be visited one by one and kept or removed, or all removed at once.</p>
 *
 * <p>Changes of the bitmap by others (signalled by its layer) are recounted
 * once they rest for {@link #RECOUNT_DELAY} ms, e.g. after a brush stroke.
 * Removals here update the counts directly, keeping the visiting order.</p>
 */
public class RegionsDialog extends JDialog {

    /** Bins of the size histogram: 1 &hellip; 255 px, and &ge; 256 px. */
    public static final int BINS = HistogramPanel.BINS;
    /** Zoom at least used when visiting a region. */
    public static final double VISIT_ZOOM = 8;
    /** Milliseconds the bitmap has to rest after a change before it's recounted. */
    public static final int RECOUNT_DELAY = 400;
    /** Milliseconds the size limit has to rest (e.g. while dragging it) before the first marked region is shown. */
    public static final int VISIT_FIRST_DELAY = 300;

    private static final Color MARK_COLOR = new Color(0x0090FF);
    private static final Color CURRENT_COLOR = new Color(0xFF00C0);
    /** Marks around a region, in screen pixels. */
    private static final double MARK_MARGIN = 6;
    /** More marks are drawn as plain squares, without antialiasing (fast). */
    private static final int MAX_ROUND_MARKS = 5000;

    private final LayeredImagePanel viewer;
    private final Bitmap bitmap;
    private final Layer bitmapLayer;
    /** Makes removals undoable. */
    private final BitmapRecorder recorder;
    private final MarkLayer markLayer = new MarkLayer();
    private final PropertyChangeListener bitmapListener;
    /** Recounts after changes by others, once they rest. */
    private final Timer recountTimer;
    /** Shows the first marked region once the size limit rests. */
    private final Timer visitFirstTimer;

    private final HistogramPanel histogramPanel;
    private final JLabel summaryLabel;
    private final JLabel markedLabel;
    private final JLabel visitLabel;
    private final JButton previousButton;
    private final JButton keepButton;
    private final JButton removeButton;
    private final JButton removeAllButton;
    private final JCheckBox showMarksCheckBox;
    private final JRadioButton piecesButton;
    private final JRadioButton holesButton;

    /** If the holes in the bitmap are verified (and filled), else its regions (and erased). */
    private boolean holes = false;
    private Regions regions;
    /** Regions removed here since the last count, and those that aren't holes. */
    private final BitSet removed = new BitSet();
    /** Regions per size bin, without the removed ones. */
    private long[] histogram = new long[BINS];
    /** Regions & ink pixels, without the removed ones. */
    private int regionCount;
    private long foreground;
    /** Regions marked (size &le; limit, not removed), in scan order. */
    private int[] marked = new int[0];
    /** Index into {@link #marked} of the region visited, -1 if none. */
    private int visited = -1;
    /** While this dialog changes the bitmap itself: not to be recounted. */
    private boolean changingBitmap = false;



    /**
     * @param recorder Of the bitmap to verify, e.g. the ink: every removal
     *        (one or all marked) becomes one undoable edit.
     * @param bitmapLayer Its layer: content changes trigger a recount.
     */
    public RegionsDialog(final Window owner, final LayeredImagePanel viewer,
            final BitmapRecorder recorder, final Layer bitmapLayer) {
        super(owner, "Verify regions", ModalityType.MODELESS);
        this.viewer = Objects.requireNonNull(viewer);
        this.recorder = Objects.requireNonNull(recorder);
        bitmap = recorder.getBitmap();
        this.bitmapLayer = Objects.requireNonNull(bitmapLayer);

        visitFirstTimer = new Timer(VISIT_FIRST_DELAY, e -> visit(0));
        visitFirstTimer.setRepeats(false);

        histogramPanel = new HistogramPanel();
        histogramPanel.setBorder(BorderFactory.createLineBorder(Color.LIGHT_GRAY));
        histogramPanel.setBinFormat(RegionsDialog::sizeLabel, new int[] {0, 31, 63, 127, BINS - 1}, "regions");
        histogramPanel.setBarColor(new Color(0x404040));
        histogramPanel.setForegroundColor(new Color(0, 144, 255, 40));
        histogramPanel.setCutoff(1);
        histogramPanel.setToolTipText("click or drag to mark the regions up to a size");
        histogramPanel.addPropertyChangeListener(HistogramPanel.CUTOFF_PROPERTY, e -> {
            updateMarked(-1);
            visitFirstTimer.restart();
        });

        summaryLabel = new JLabel();
        markedLabel = new JLabel();
        visitLabel = new JLabel();

        previousButton = new JButton("◀ Previous");
        previousButton.setToolTipText("Go to the previous marked region");
        // From none visited: the last one
        previousButton.addActionListener(e -> visit(visited < 0 ? marked.length - 1 : visited - 1));
        keepButton = new JButton("Keep ▶");
        keepButton.setToolTipText("Leave this region, go to the next one (Enter)");
        keepButton.addActionListener(e -> visit(visited + 1));
        removeButton = new JButton("Remove ✕");
        removeButton.setToolTipText("Erase this region, go to the next one (Delete)");
        removeButton.addActionListener(e -> removeVisited());
        removeAllButton = new JButton();
        removeAllButton.setToolTipText("Erase all marked regions at once");
        removeAllButton.addActionListener(e -> removeAllMarked());
        showMarksCheckBox = new JCheckBox("Show marks", true);
        showMarksCheckBox.addActionListener(e -> markLayer.setVisible(showMarksCheckBox.isSelected()));

        final JButton closeButton = new JButton("Close");
        closeButton.addActionListener(e -> setVisible(false));

        piecesButton = new JRadioButton("Ink pieces", true);
        piecesButton.setToolTipText("Connected pieces of ink, e.g. noise specks: removing erases them");
        holesButton = new JRadioButton("Holes in ink");
        holesButton.setToolTipText("Paper enclosed by ink, e.g. gaps inside thick strokes: removing fills them");
        final ButtonGroup modes = new ButtonGroup();
        modes.add(piecesButton);
        modes.add(holesButton);
        piecesButton.addActionListener(e -> setHoles(false));
        holesButton.addActionListener(e -> setHoles(true));

        final JPanel north = new JPanel();
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        north.add(row(piecesButton, holesButton));
        north.add(row(summaryLabel));

        final JPanel south = new JPanel();
        south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS));
        south.add(row(markedLabel));
        south.add(row(previousButton, keepButton, removeButton));
        south.add(row(visitLabel));
        south.add(row(removeAllButton, showMarksCheckBox));
        final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(closeButton);
        south.add(buttons);

        final JPanel content = new JPanel(new BorderLayout(0, 4));
        content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        content.add(north, BorderLayout.NORTH);
        content.add(histogramPanel, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().setDefaultButton(keepButton);
        Help.install(getRootPane(), Help.Topic.INK);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "removeVisited");
        getRootPane().getActionMap().put("removeVisited", new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                if(removeButton.isEnabled()) {
                    removeVisited();
                }
            }
        });
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);

        recountTimer = new Timer(RECOUNT_DELAY, e -> recount());
        recountTimer.setRepeats(false);
        bitmapListener = e -> {
            if(Layer.CONTENT_PROPERTY.equals(e.getPropertyName()) && isVisible() && !changingBitmap) {
                recountTimer.restart();
            }
        };
        // Wide enough for the longest texts
        summaryLabel.setText(String.format(Locale.ROOT, SUMMARY_FORMAT,
                9_999_999, "regions", 99_999_999L, "hole", 9_999_999L, 9_999_999L, 9_999_999L));
        visitLabel.setText(String.format(Locale.ROOT, VISIT_FORMAT, 9_999_999, 9_999_999, 99_999, 99_999, 99_999));
        pack();
    }

    private static final String SUMMARY_FORMAT = "%,d %s, %,d %s px · 1 px: %,d · 2 px: %,d · 3 px: %,d";
    private static final String VISIT_FORMAT = "%,d / %,d: %,d px at (%d, %d)";

    private static JPanel row(final Component... components) {
        final JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        for(final Component component : components) {
            row.add(component);
        }
        return row;
    }

    /** @return What is verified, plural. */
    private String things() {
        return holes ? "holes" : "regions";
    }

    /** Verifies the holes in the ink or its pieces; counts again. */
    private void setHoles(final boolean holes) {
        if(holes == this.holes) {
            return;
        }
        this.holes = holes;
        (holes ? holesButton : piecesButton).setSelected(true);
        removeButton.setText(holes ? "Fill ■" : "Remove ✕");
        removeButton.setToolTipText(holes ? "Fill this hole with ink, go to the next one (Delete)"
                : "Erase this region, go to the next one (Delete)");
        removeAllButton.setToolTipText(holes ? "Fill all marked holes at once" : "Erase all marked regions at once");
        histogramPanel.setBinFormat(RegionsDialog::sizeLabel, new int[] {0, 31, 63, 127, BINS - 1}, things());
        visited = -1;
        if(isVisible()) {
            recount();
            visit(0);
        }
    }

    /** @return The size of the bin: bin i holds i + 1 px, the last one more. */
    private static String sizeLabel(final int bin) {
        return bin < BINS - 1 ? (bin + 1) + " px" : "≥ " + BINS + " px";
    }

    /** @return The bin of a region size. */
    private static int sizeBin(final int size) {
        return Math.min(size, BINS) - 1;
    }

    /**
     * @return The largest size marked: the bins below the histogram's cutoff
     * are marked, bin i holds i + 1 px, so cutoff 0 marks none.
     */
    private int getSizeLimit() {
        final int cutoff = histogramPanel.getCutoff();
        return cutoff < BINS ? cutoff : Integer.MAX_VALUE;
    }

    private String describeLimit() {
        final int limit = getSizeLimit();
        return limit == Integer.MAX_VALUE ? "any size" : limit == 0 ? "no size" : "≤ " + limit + " px";
    }



    /**
     * Shows the dialog and the marks, recounted, and the first marked
     * region; hiding removes the marks.
     */
    @Override
    public void setVisible(final boolean visible) {
        final boolean opening = visible && !isVisible();
        if(opening) {
            bitmapLayer.addPropertyChangeListener(bitmapListener);
            if(!viewer.getLayers().contains(markLayer)) {
                viewer.addOverlay(markLayer);
            }
            recount();
            visit(0);
        } else if(!visible && isVisible()) {
            recountTimer.stop();
            visitFirstTimer.stop();
            bitmapLayer.removePropertyChangeListener(bitmapListener);
            viewer.removeOverlay(markLayer);
        }
        super.setVisible(visible);
        if(opening) {
            // Space presses Keep too, not the first button
            keepButton.requestFocusInWindow();
        }
    }

    /**
     * Labels the bitmap's regions again (after it changed). The visit goes on
     * where it was: at the first marked region at or after the visited one in
     * scan order, without moving the view.
     */
    private void recount() {
        recountTimer.stop();
        // Where the visit was, to go on from there
        final Rectangle wasVisiting = visited >= 0 ? regions.getBounds(marked[visited]) : null;
        final Cursor cursor = getCursor();
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            if(holes) {
                // Paper between 8-connected ink is 4-connected
                final Bitmap paper = bitmap.copy();
                paper.invert();
                regions = Regions.of(paper, false);
            } else {
                regions = Regions.of(bitmap);
            }
        } finally {
            setCursor(cursor);
        }
        removed.clear();
        histogram = new long[BINS];
        regionCount = 0;
        foreground = 0;
        for(int i=0; i<regions.getCount(); i++) {
            if(holes && regions.touchesBorder(i)) {
                // Not enclosed: the paper around the writing
                removed.set(i);
            } else {
                histogram[sizeBin(regions.getSize(i))]++;
                regionCount++;
                foreground += regions.getSize(i);
            }
        }
        updateCounts();
        updateMarked(wasVisiting == null ? -1 : firstMarkedFrom(wasVisiting));
    }

    private void updateCounts() {
        histogramPanel.setHistogram(histogram);
        summaryLabel.setText(String.format(Locale.ROOT, SUMMARY_FORMAT,
                regionCount, things(), foreground, holes ? "hole" : "ink", histogram[0], histogram[1], histogram[2]));
    }

    /**
     * Marks the regions up to the size limit.
     *
     * @param visit The index into the new marks visited (the view isn't
     * moved), -1 for none.
     */
    private void updateMarked(final int visit) {
        if(regions == null) {
            return;
        }
        final int limit = getSizeLimit();
        final int[] list = new int[regions.getCount()];
        int n = 0;
        for(int i=0; i<regions.getCount(); i++) {
            if(regions.getSize(i) <= limit && !removed.get(i)) {
                list[n++] = i;
            }
        }
        marked = Arrays.copyOf(list, n);
        visited = visit < marked.length ? visit : -1;
        updateVisit();
    }

    /**
     * @return The index of the first marked region at or after a place in scan
     * order (by the top left of the bounds), -1 if none.
     */
    private int firstMarkedFrom(final Rectangle place) {
        final int limit = getSizeLimit();
        int index = 0;
        for(int i=0; i<regions.getCount(); i++) {
            if(regions.getSize(i) > limit || removed.get(i)) {
                continue;
            }
            final Rectangle b = regions.getBounds(i);
            if(b.y > place.y || b.y == place.y && b.x >= place.x) {
                return index;
            }
            index++;
        }
        return -1;
    }

    /** Centers the viewer on a marked region (wrapping around), zoomed in enough to see it. */
    private void visit(final int index) {
        if(marked.length == 0) {
            return;
        }
        visited = Math.floorMod(index, marked.length);
        final Rectangle bounds = regions.getBounds(marked[visited]);
        if(viewer.getZoom() < VISIT_ZOOM) {
            viewer.setZoom(VISIT_ZOOM);
        }
        viewer.centerOn(bounds.getCenterX(), bounds.getCenterY());
        updateVisit();
    }

    private void updateVisit() {
        final boolean any = marked.length > 0;
        previousButton.setEnabled(any);
        keepButton.setEnabled(any);
        removeButton.setEnabled(visited >= 0);
        removeAllButton.setEnabled(any);
        removeAllButton.setText(String.format(Locale.ROOT, "%s all %,d marked", holes ? "Fill" : "Remove",
                marked.length));
        markedLabel.setText(String.format(Locale.ROOT, "Marked: %,d %s of %s", marked.length, things(),
                describeLimit()));
        if(visited < 0) {
            visitLabel.setText(any ? "Keep ▶ goes to the first one" : "Nothing marked");
        } else {
            final int region = marked[visited];
            final Rectangle b = regions.getBounds(region);
            visitLabel.setText(String.format(Locale.ROOT, VISIT_FORMAT,
                    visited + 1, marked.length, regions.getSize(region), b.x, b.y));
        }
        markLayer.contentChanged();
    }

    /** @return If the counts were up to date; else recounted now (the regions changed). */
    private boolean ensureCounted() {
        if(recountTimer.isRunning()) {
            recount();
            return false;
        }
        return true;
    }

    /** Erases regions (fills holes) of the current count in the bitmap, without recounting. */
    private void erase(final int... toErase) {
        final boolean record = !recorder.isRecording();
        if(record) {
            recorder.begin();
        }
        regions.paint(bitmap, holes, toErase);
        if(record) {
            recorder.end(holes
                    ? (toErase.length == 1 ? "Fill hole" : String.format(Locale.ROOT, "Fill %,d holes", toErase.length))
                    : (toErase.length == 1 ? "Remove region"
                            : String.format(Locale.ROOT, "Remove %,d regions", toErase.length)));
        }
        for(final int region : toErase) {
            removed.set(region);
            histogram[sizeBin(regions.getSize(region))]--;
            regionCount--;
            foreground -= regions.getSize(region);
        }
        changingBitmap = true;
        try {
            bitmapLayer.contentChanged();
        } finally {
            changingBitmap = false;
        }
        updateCounts();
    }

    /** Erases the visited region and visits the next one. */
    private void removeVisited() {
        if(visited < 0 || !ensureCounted()) {
            return;
        }
        erase(marked[visited]);
        final int[] rest = new int[marked.length - 1];
        System.arraycopy(marked, 0, rest, 0, visited);
        System.arraycopy(marked, visited + 1, rest, visited, rest.length - visited);
        marked = rest;
        if(marked.length == 0) {
            visited = -1;
            updateVisit();
        } else {
            // The next one moved up to this index
            visit(visited);
        }
    }

    private void removeAllMarked() {
        if(marked.length == 0 || !ensureCounted()) {
            return;
        }
        final int answer = JOptionPane.showConfirmDialog(this,
                String.format(Locale.ROOT, "%s all %,d marked %s of %s?", holes ? "Fill" : "Erase", marked.length,
                        things(), describeLimit()),
                holes ? "Fill holes" : "Remove regions", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if(answer != JOptionPane.OK_OPTION) {
            return;
        }
        erase(marked);
        marked = new int[0];
        visited = -1;
        updateVisit();
    }



    /** Circles around the marked regions, constant size on screen; the visited one highlighted. */
    private final class MarkLayer extends Layer {

        MarkLayer() {
            super("Marks", null);
        }

        @Override
        protected boolean hasToggleButton() {
            // The dialog has its own check box; the layer exists only while it's shown
            return false;
        }

        @Override
        protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
            if(regions == null || marked.length == 0) {
                return;
            }
            final boolean round = marked.length <= MAX_ROUND_MARKS;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    round ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
            final double margin = MARK_MARGIN / zoom;
            g.setColor(MARK_COLOR);
            g.setStroke(new BasicStroke((float)(1.5 / zoom)));
            final int current = visited >= 0 ? marked[visited] : -1;
            for(final int r : marked) {
                if(r != current) {
                    mark(g, r, margin, region, round);
                }
            }
            if(current >= 0) {
                g.setColor(CURRENT_COLOR);
                g.setStroke(new BasicStroke((float)(3 / zoom)));
                mark(g, current, 2 * margin, region, true);
            }
        }

        private void mark(final Graphics2D g, final int r, final double margin,
                final Rectangle visible, final boolean round) {
            final Rectangle b = regions.getBounds(r);
            // Circle around the bounding box: radius half its diagonal plus the margin
            final double radius = Math.hypot(b.width, b.height) / 2 + margin;
            final double cx = b.getCenterX();
            final double cy = b.getCenterY();
            if(cx + radius < visible.x || cy + radius < visible.y
                    || cx - radius > visible.getMaxX() || cy - radius > visible.getMaxY()) {
                return;
            }
            g.draw(round
                    ? new Ellipse2D.Double(cx - radius, cy - radius, 2 * radius, 2 * radius)
                    : new Rectangle2D.Double(cx - radius, cy - radius, 2 * radius, 2 * radius));
        }
    }
}
