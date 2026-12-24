package knowledge.ink;

import java.util.Objects;



/**
 * Choices kept from one binarization to the next (e.g. word by word).
 * The cutoff isn't kept: every region starts at its own Otsu cutoff, as
 * adapting to the region is the point (with two cutoffs, the weak one keeps
 * its distance from the strong one).
 */
public final class BinarizationSettings {

    /** How ink is told from paper. */
    public enum Method {
        /** One cutoff for the whole region. */
        CUTOFF("One cutoff"),
        /** A strong cutoff for certain ink, a weak one for fainter ink connected to it. */
        HYSTERESIS("Two cutoffs (connected)"),
        /** A cutoff per pixel from its surroundings (Sauvola). */
        ADAPTIVE("Adaptive (Sauvola)");

        private final String displayName;

        private Method(final String displayName) {
            this.displayName = displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    public static final int MIN_WINDOW = 3;
    public static final int MAX_WINDOW = 999;
    public static final double MIN_SENSITIVITY = 0.01;
    public static final double MAX_SENSITIVITY = 1;

    private Method method = Method.CUTOFF;
    /** Weak cutoff minus strong cutoff, towards the paper. */
    private int hysteresisGap = 30;
    private int window = 51;
    private double sensitivity = 0.2;
    private Channel channel = Channel.LUMINANCE;
    /** If thresholding the distance to the ink colors instead of the channel. */
    private boolean useInkColors = false;
    /** Kept while the channel is used, for switching back; {@code null} until picked. */
    private InkColors inkColors = null;
    private boolean brightForeground = false;
    private boolean logScale = true;
    private float opacity = 0.6f;



    public BinarizationSettings() {
    }



    public Method getMethod() {
        return method;
    }

    public void setMethod(final Method method) {
        this.method = Objects.requireNonNull(method);
    }

    /** @return With two cutoffs: how far the weak one lies from the strong one, towards the paper. */
    public int getHysteresisGap() {
        return hysteresisGap;
    }

    /** @param gap Clamped to [0, 255]. */
    public void setHysteresisGap(final int gap) {
        hysteresisGap = Math.max(0, Math.min(255, gap));
    }

    /** @return Adaptive: the window's width & height in pixels, odd. */
    public int getWindow() {
        return window;
    }

    /** @param window Made odd, clamped to [{@link #MIN_WINDOW}, {@link #MAX_WINDOW}]. */
    public void setWindow(final int window) {
        this.window = Math.max(MIN_WINDOW, Math.min(MAX_WINDOW, window | 1));
    }

    /** @return Adaptive: Sauvola's k, larger keeps less ink. */
    public double getSensitivity() {
        return sensitivity;
    }

    /** @param sensitivity Clamped to [{@link #MIN_SENSITIVITY}, {@link #MAX_SENSITIVITY}]. */
    public void setSensitivity(final double sensitivity) {
        this.sensitivity = Double.isNaN(sensitivity) ? 0.2
                : Math.max(MIN_SENSITIVITY, Math.min(MAX_SENSITIVITY, sensitivity));
    }

    /** @return If the ink colors are thresholded instead of the channel (if there are any). */
    public boolean isUseInkColors() {
        return useInkColors;
    }

    public void setUseInkColors(final boolean useInkColors) {
        this.useInkColors = useInkColors;
    }

    /** @return The picked colors, {@code null} if none yet. */
    public InkColors getInkColors() {
        return inkColors;
    }

    public void setInkColors(final InkColors inkColors) {
        this.inkColors = inkColors;
    }

    /** @return What is thresholded: the ink colors if used & picked, else the channel. */
    public ValueSource getSource() {
        return useInkColors && inkColors != null ? inkColors : channel;
    }

    /** @return If ink is at the bright end of the source's values (never with ink colors). */
    public boolean isSourceBrightForeground() {
        return brightForeground && !(getSource() instanceof InkColors);
    }

    public Channel getChannel() {
        return channel;
    }

    public void setChannel(final Channel channel) {
        this.channel = Objects.requireNonNull(channel);
    }

    /** @return If the ink is brighter than the background (values &ge; cutoff are ink). */
    public boolean isBrightForeground() {
        return brightForeground;
    }

    public void setBrightForeground(final boolean brightForeground) {
        this.brightForeground = brightForeground;
    }

    public boolean isLogScale() {
        return logScale;
    }

    public void setLogScale(final boolean logScale) {
        this.logScale = logScale;
    }

    /** @return The opacity of the ink overlay, in [0, 1]. */
    public float getOpacity() {
        return opacity;
    }

    public void setOpacity(final float opacity) {
        this.opacity = Math.max(0, Math.min(1, opacity));
    }

}
