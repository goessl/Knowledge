package knowledge.ink;

import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;



/**
 * Reads rows of an image as non-premultiplied sRGB ARGB, like
 * {@link BufferedImage#getRGB(int, int, int, int, int[], int, int)}, but
 * directly from the raster for the common types (several times faster).
 *
 * <p>Only through {@code getDataElements}, never the raw data buffer: that
 * would stop Java2D from accelerating the drawing of the image.</p>
 */
final class RowReader {

    private final BufferedImage image;
    private final WritableRaster raster;
    private final int type;
    private final int width;
    private byte[] bytes;
    private int[] ints;

    RowReader(final BufferedImage image) {
        this.image = image;
        raster = image.getRaster();
        type = image.getType();
        width = image.getWidth();
    }

    void read(final int y, final int[] argb) {
        switch(type) {
            case BufferedImage.TYPE_INT_ARGB:
                ints = (int[])raster.getDataElements(0, y, width, 1, ints);
                System.arraycopy(ints, 0, argb, 0, width);
                break;
            case BufferedImage.TYPE_INT_RGB:
                ints = (int[])raster.getDataElements(0, y, width, 1, ints);
                for(int x=0; x<width; x++) {
                    argb[x] = 0xFF000000 | ints[x];
                }
                break;
            case BufferedImage.TYPE_3BYTE_BGR:
                // Data elements in band order: R, G, B
                bytes = (byte[])raster.getDataElements(0, y, width, 1, bytes);
                for(int x=0, i=0; x<width; x++, i+=3) {
                    argb[x] = 0xFF000000
                            | (bytes[i] & 0xFF) << 16
                            | (bytes[i + 1] & 0xFF) << 8
                            | (bytes[i + 2] & 0xFF);
                }
                break;
            case BufferedImage.TYPE_4BYTE_ABGR:
                // Data elements in band order: R, G, B, A
                bytes = (byte[])raster.getDataElements(0, y, width, 1, bytes);
                for(int x=0, i=0; x<width; x++, i+=4) {
                    argb[x] = (bytes[i + 3] & 0xFF) << 24
                            | (bytes[i] & 0xFF) << 16
                            | (bytes[i + 1] & 0xFF) << 8
                            | (bytes[i + 2] & 0xFF);
                }
                break;
            default:
                // Any color model, e.g. gray, indexed, premultiplied, 16 bit
                image.getRGB(0, y, width, 1, argb, 0, width);
                break;
        }
    }
}
