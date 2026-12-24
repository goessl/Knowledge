package knowledge.ink;

import java.awt.Color;



/** A value in [0, 255] per pixel, derived from its ARGB color. */
public enum Channel implements ValueSource {

    /** Perceived brightness, Rec. 601 weights (0.299 R + 0.587 G + 0.114 B). */
    LUMINANCE("Luminance", new Color(0x404040)) {
        @Override
        public int value(final int argb) {
            final int r = (argb >> 16) & 0xFF;
            final int g = (argb >> 8) & 0xFF;
            final int b = argb & 0xFF;
            return (r * 299 + g * 587 + b * 114 + 500) / 1000;
        }
    },
    RED("Red", new Color(0xC83232)) {
        @Override
        public int value(final int argb) {
            return (argb >> 16) & 0xFF;
        }
    },
    GREEN("Green", new Color(0x2E9A3A)) {
        @Override
        public int value(final int argb) {
            return (argb >> 8) & 0xFF;
        }
    },
    BLUE("Blue", new Color(0x3050C8)) {
        @Override
        public int value(final int argb) {
            return argb & 0xFF;
        }
    };

    private final String displayName;
    /** E.g. for drawing its histogram. */
    public final Color color;

    private Channel(final String displayName, final Color color) {
        this.displayName = displayName;
        this.color = color;
    }

    /** @return The channel's value of the color, in [0, 255]. */
    @Override
    public abstract int value(int argb);

    @Override
    public String toString() {
        return displayName;
    }
}
