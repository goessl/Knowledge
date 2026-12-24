package knowledge.schema;

import java.awt.Component;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;



/**
 * Reading and saving schema files: a schema as text ({@link Schema#toText}),
 * in UTF-8. The file choosers start in the schemas that come with Knowledge,
 * then in the directory used last.
 */
final class SchemaFiles {
    private SchemaFiles() { }

    private static final String SUFFIX = "schema";
    private static final FileNameExtensionFilter FILE_FILTER =
            new FileNameExtensionFilter("Schemas (*." + SUFFIX + ")", SUFFIX);
    /** the default one of the file chooser if it isn't there */
    private static File directory = new File("schemas").getAbsoluteFile();



    static Schema read(final File file) throws IOException, SchemaException {
        final String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        return Schema.parseText(text.startsWith("\uFEFF") ? text.substring(1) : text); //byte order mark
    }

    static void write(final File file, final Schema schema) throws IOException {
        Files.write(file.toPath(), schema.toText().getBytes(StandardCharsets.UTF_8));
    }

    private static JFileChooser chooser() {
        final JFileChooser chooser = new JFileChooser(directory.isDirectory() ? directory : null);
        chooser.setFileFilter(FILE_FILTER);
        return chooser;
    }

    /**
     * Lets the user choose a schema file and reads it.
     *
     * @return the schema, null if cancelled or it can't be read: the user was
     *         told why
     */
    static Schema open(final Component parent) {
        final JFileChooser chooser = chooser();
        if(chooser.showDialog(parent, "Import") != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        directory = chooser.getCurrentDirectory();
        final File file = chooser.getSelectedFile();
        String problem;
        try {
            final Schema schema = read(file);
            if(!schema.isEmpty()) {
                return schema;
            }
            problem = "There are no types in it.";
        } catch(final SchemaException ex) {
            problem = ex.getMessage();
        } catch(final IOException | InvalidPathException ex) {
            problem = "Reading it failed: " + ex;
        }
        JOptionPane.showMessageDialog(parent, file.getName() + " can't be imported.\n" + problem,
                "Import schema", JOptionPane.ERROR_MESSAGE);
        return null;
    }

    /** Lets the user save the schema as a file. */
    static void save(final Component parent, final Schema schema) {
        final JFileChooser chooser = chooser();
        if(chooser.showDialog(parent, "Export") != JFileChooser.APPROVE_OPTION) {
            return;
        }
        directory = chooser.getCurrentDirectory();
        File file = chooser.getSelectedFile();
        if(chooser.getFileFilter()==FILE_FILTER && !FILE_FILTER.accept(file)) {
            file = new File(file.getPath() + "." + SUFFIX);
        }
        if(file.exists() && JOptionPane.showConfirmDialog(parent,
                file.getName() + " exists, replace it?", "Export schema",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            write(file, schema);
        } catch(final IOException | InvalidPathException ex) {
            JOptionPane.showMessageDialog(parent, "Saving " + file.getName() + " failed: " + ex,
                    "Export schema", JOptionPane.ERROR_MESSAGE);
        }
    }
}
