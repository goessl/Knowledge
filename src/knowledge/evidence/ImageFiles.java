package knowledge.evidence;

import betterswing.blobs.ImmutableFileBlob;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Transparency;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;



/**
 * Choosing, reading and saving the image files of evidence; the file
 * choosers start in the directory used last.
 */
public final class ImageFiles {
    private ImageFiles() { }

    private static final FileNameExtensionFilter FILE_FILTER =
            new FileNameExtensionFilter("Image files", ImageIO.getReaderFileSuffixes());
    private static File directory = null;



    /**
     * @return the image, null if there is none or it isn't readable
     */
    static BufferedImage read(final Image image) {
        if(image==null || image.isNone()) {
            return null;
        }
        try(final InputStream in = image.read().getStream()) {
            return asShown(ImageIO.read(in));
        } catch(final IOException | RuntimeException ex) { //some readers throw any on damaged images
            return null; //damaged image, or the database is gone
        }
    }

    /**
     * Gray images are read with another brightness than they are shown with,
     * and the color of transparent pixels isn't seen: neither may count when
     * ink is detected.
     *
     * @return the image in opaque colors, on white
     */
    private static BufferedImage asShown(final BufferedImage image) {
        if(image==null || image.getTransparency()==Transparency.OPAQUE
                && image.getColorModel().getNumColorComponents()==3) {
            return image;
        }
        final BufferedImage shown = new BufferedImage(image.getWidth(), image.getHeight(),
                BufferedImage.TYPE_3BYTE_BGR);
        final Graphics2D g = shown.createGraphics();
        g.drawImage(image, 0, 0, Color.WHITE, null);
        g.dispose();
        return shown;
    }

    private static void showError(final Component parent, final String what, final Exception ex) {
        JOptionPane.showMessageDialog(parent, what + ex.getMessage(),
                ex.getClass().getSimpleName(), JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Lets the user choose image files and reads them.
     *
     * @param parent dialog parent
     * @param several whether more than one may be chosen
     * @return the readable images, empty if cancelled
     */
    public static List<ImmutableFileBlob> chooseImages(final Component parent, final boolean several) {
        final JFileChooser chooser = new JFileChooser(directory);
        chooser.setFileFilter(FILE_FILTER);
        chooser.setMultiSelectionEnabled(several);
        if(chooser.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return Collections.emptyList();
        }
        directory = chooser.getCurrentDirectory();
        final List<ImmutableFileBlob> images = new ArrayList<>();
        for(final File file : several ? chooser.getSelectedFiles() : new File[]{chooser.getSelectedFile()}) {
            try {
                images.add(new ImmutableFileBlob(file));
            } catch(final IOException | InvalidPathException ex) {
                showError(parent, file + ": ", ex);
            }
        }
        return images;
    }

    /** Lets the user save the image as a file. */
    static void save(final Component parent, final String name, final Image image) {
        if(image==null || image.isNone()) {
            JOptionPane.showMessageDialog(parent, "No file loaded!",
                    "Nothing to save", JOptionPane.ERROR_MESSAGE);
            return;
        }
        final JFileChooser chooser = new JFileChooser(directory);
        chooser.setSelectedFile(new File(directory, name!=null ? name : ""));
        if(chooser.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION) {
            directory = chooser.getCurrentDirectory();
            final File file = chooser.getSelectedFile();
            if(file.exists() && JOptionPane.showConfirmDialog(parent,
                    file.getName() + " exists, replace it?", "Save image",
                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
                return;
            }
            try(final InputStream in = image.read().getStream()) {
                Files.copy(in, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch(final IOException | InvalidPathException ex) { //e.g. a name with a colon
                showError(parent, "", ex);
            }
        }
    }
}
