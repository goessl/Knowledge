package knowledge.ink;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Locale;
import java.util.Objects;
import java.util.function.IntFunction;
import javax.swing.JComponent;



/**
 * Histogram of 8-bit values (256 bins) with a cutoff: click or drag to set it.
 * The side of the cutoff that is foreground is shaded. The cutoff is a
 * boundary between bins, in [0, 256]: foreground are the bins below it (or
 * from it up, if the foreground is bright), so all or none can be chosen.
 *
 * <p>Optionally a second cutoff within the foreground (e.g. the strong one
 * of two): shaded once more, drawn dashed; a click or drag moves the
 * nearer of the two.</p>
 *
 * <p>Fires {@link #CUTOFF_PROPERTY} and {@link #SECOND_CUTOFF_PROPERTY}
 * when they change.</p>
 */
public class HistogramPanel extends JComponent {

    public static final String CUTOFF_PROPERTY = "cutoff";
    public static final String SECOND_CUTOFF_PROPERTY = "secondCutoff";

    public static final int BINS = 256;

    private static final int MARGIN = 4;
    private static final Color CUTOFF_COLOR = new Color(0xE00000);

    private long[] histogram = new long[BINS];
    private long total = 0;
    private int cutoff = 128;
    /** -1 if none. */
    private int secondCutoff = -1;
    private boolean cutoffEnabled = true;
    /** While dragging: if the second cutoff is moved. */
    private boolean draggingSecond = false;
    private boolean brightForeground = false;
    private boolean logScale = true;
    private Color barColor = Color.DARK_GRAY;
    private Color foregroundColor = new Color(255, 0, 0, 40);
    /** Name of a bin, for the axis & tool tips. */
    private IntFunction<String> binLabel = Integer::toString;
    /** Bins labelled on the axis. */
    private int[] ticks = {0, 64, 128, 192, 255};
    /** What is counted, for the tool tips. */
    private String countUnit = "px";



    public HistogramPanel() {
        setOpaque(true);
        setBackground(Color.WHITE);
        setForeground(Color.GRAY);
        // Enables getToolTipText(MouseEvent)
        setToolTipText("");

        final MouseAdapter mouseHandler = new MouseAdapter() {
            @Override
            public void mousePressed(final MouseEvent e) {
                if(!cutoffEnabled) {
                    return;
                }
                final int boundary = boundaryAt(e.getX());
                draggingSecond = secondCutoff >= 0
                        && Math.abs(boundary - secondCutoff) < Math.abs(boundary - cutoff);
                drag(boundary);
            }

            @Override
            public void mouseDragged(final MouseEvent e) {
                if(cutoffEnabled) {
                    drag(boundaryAt(e.getX()));
                }
            }

            private void drag(final int bin) {
                if(draggingSecond) {
                    setSecondCutoff(bin);
                } else {
                    setCutoff(bin);
                }
            }
        };
        addMouseListener(mouseHandler);
        addMouseMotionListener(mouseHandler);
    }



    /** @param histogram 256 bins, copied. */
    public void setHistogram(final long[] histogram) throws IllegalArgumentException {
        if(histogram.length != BINS) {
            throw new IllegalArgumentException("Needs " + BINS + " bins: " + histogram.length);
        }
        this.histogram = histogram.clone();
        total = 0;
        for(final long count : histogram) {
            total += count;
        }
        repaint();
    }

    public int getCutoff() {
        return cutoff;
    }

    /** @param cutoff The boundary between bins, clamped to [0, 256]: foreground below it (or from it up). */
    public void setCutoff(final int cutoff) {
        final int old = this.cutoff;
        this.cutoff = Math.max(0, Math.min(BINS, cutoff));
        if(old != this.cutoff) {
            repaint();
            firePropertyChange(CUTOFF_PROPERTY, old, this.cutoff);
        }
    }

    /** @return The second cutoff, -1 if none. */
    public int getSecondCutoff() {
        return secondCutoff;
    }

    /** @param secondCutoff -1 for none, else a boundary like the cutoff, clamped to [0, 256]. */
    public void setSecondCutoff(final int secondCutoff) {
        final int old = this.secondCutoff;
        this.secondCutoff = secondCutoff < 0 ? -1 : Math.min(BINS, secondCutoff);
        if(old != this.secondCutoff) {
            repaint();
            firePropertyChange(SECOND_CUTOFF_PROPERTY, old, this.secondCutoff);
        }
    }

    /** @param cutoffEnabled If the cutoffs are shown and can be set, else just the histogram. */
    public void setCutoffEnabled(final boolean cutoffEnabled) {
        this.cutoffEnabled = cutoffEnabled;
        repaint();
    }

    public void setBrightForeground(final boolean brightForeground) {
        this.brightForeground = brightForeground;
        repaint();
    }

    /** @param logScale Logarithmic counts: small peaks (ink) stay visible beside the large (paper). */
    public void setLogScale(final boolean logScale) {
        this.logScale = logScale;
        repaint();
    }

    public void setBarColor(final Color barColor) {
        this.barColor = Objects.requireNonNull(barColor);
        repaint();
    }

    /** @param foregroundColor Shades the foreground side, should be translucent. */
    public void setForegroundColor(final Color foregroundColor) {
        this.foregroundColor = Objects.requireNonNull(foregroundColor);
        repaint();
    }

    /**
     * How bins are named and labelled, by default as values 0 &hellip; 255
     * counting pixels.
     *
     * @param binLabel Name of a bin, e.g. "12 px".
     * @param ticks Bins labelled on the axis.
     * @param countUnit What is counted, e.g. "regions".
     */
    public void setBinFormat(final IntFunction<String> binLabel, final int[] ticks, final String countUnit) {
        this.binLabel = Objects.requireNonNull(binLabel);
        this.ticks = ticks.clone();
        this.countUnit = Objects.requireNonNull(countUnit);
        repaint();
    }



    /** @return The area of the bars, without the axis labels. */
    private Rectangle getPlotArea() {
        final Insets insets = getInsets();
        final int labelHeight = getFontMetrics(getFont()).getHeight();
        return new Rectangle(
                insets.left + MARGIN,
                insets.top + MARGIN,
                Math.max(1, getWidth() - insets.left - insets.right - 2 * MARGIN),
                Math.max(1, getHeight() - insets.top - insets.bottom - 2 * MARGIN - labelHeight));
    }

    private static int binX(final Rectangle plot, final int bin) {
        return plot.x + (int)((long)bin * plot.width / BINS);
    }

    private int binAt(final int x) {
        final Rectangle plot = getPlotArea();
        final int bin = (int)Math.floor((double)(x - plot.x) * BINS / plot.width);
        return Math.max(0, Math.min(BINS - 1, bin));
    }

    /** @return The boundary between bins nearest to the x coordinate, in [0, 256]. */
    private int boundaryAt(final int x) {
        final Rectangle plot = getPlotArea();
        final int boundary = (int)Math.round((double)(x - plot.x) * BINS / plot.width);
        return Math.max(0, Math.min(BINS, boundary));
    }

    private double scale(final long count) {
        return logScale ? Math.log1p(count) : count;
    }

    @Override
    public Dimension getPreferredSize() {
        if(isPreferredSizeSet()) {
            return super.getPreferredSize();
        }
        return new Dimension(2 * BINS + 2 * MARGIN, 180);
    }

    @Override
    protected void paintComponent(final Graphics g) {
        final Graphics2D g2 = (Graphics2D)g.create();
        try {
            g2.setColor(getBackground());
            g2.fillRect(0, 0, getWidth(), getHeight());

            final Rectangle plot = getPlotArea();
            double max = 0;
            for(final long count : histogram) {
                max = Math.max(max, scale(count));
            }

            // Foreground side, beyond the second cutoff once more
            final int split = binX(plot, cutoff);
            final int secondSplit = secondCutoff < 0 ? -1 : binX(plot, secondCutoff);
            if(cutoffEnabled) {
                g2.setColor(foregroundColor);
                shade(g2, plot, split);
                if(secondSplit >= 0) {
                    shade(g2, plot, secondSplit);
                }
            }

            // Bars
            g2.setColor(barColor);
            if(max > 0) {
                for(int i=0; i<BINS; i++) {
                    final int x0 = binX(plot, i);
                    final int x1 = Math.max(x0 + 1, binX(plot, i + 1));
                    final int h = (int)Math.round(scale(histogram[i]) / max * plot.height);
                    g2.fillRect(x0, plot.y + plot.height - h, x1 - x0, h);
                }
            }

            // Cutoff: the border between background & foreground
            if(cutoffEnabled) {
                g2.setColor(CUTOFF_COLOR);
                g2.fillRect(split - 1, plot.y, 2, plot.height);
                if(secondSplit >= 0) {
                    for(int y=plot.y; y<plot.y+plot.height; y+=8) {
                        g2.fillRect(secondSplit - 1, y, 2, Math.min(4, plot.y + plot.height - y));
                    }
                }
            }

            // Axis
            g2.setColor(getForeground());
            g2.drawLine(plot.x, plot.y + plot.height, plot.x + plot.width, plot.y + plot.height);
            final FontMetrics metrics = g2.getFontMetrics();
            final int labelY = plot.y + plot.height + metrics.getAscent() + 1;
            for(final int value : ticks) {
                final String label = binLabel.apply(value);
                final int center = (binX(plot, value) + binX(plot, value + 1)) / 2;
                final int x = Math.max(plot.x, Math.min(plot.x + plot.width - metrics.stringWidth(label),
                        center - metrics.stringWidth(label) / 2));
                g2.drawString(label, x, labelY);
            }
        } finally {
            g2.dispose();
        }
    }

    private void shade(final Graphics2D g, final Rectangle plot, final int split) {
        if(brightForeground) {
            g.fillRect(split, plot.y, plot.x + plot.width - split, plot.height);
        } else {
            g.fillRect(plot.x, plot.y, split - plot.x, plot.height);
        }
    }

    /** What is counted at the mouse, then the tool tip set. */
    @Override
    public String getToolTipText(final MouseEvent e) {
        final int bin = binAt(e.getX());
        final long count = histogram[bin];
        final String hint = getToolTipText();
        return String.format(Locale.ROOT, "%s: %,d %s (%.3f %%)%s",
                binLabel.apply(bin), count, countUnit, total > 0 ? 100.0 * count / total : 0.0,
                hint==null || hint.isEmpty() ? "" : " · " + hint);
    }
}
