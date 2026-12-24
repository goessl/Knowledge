package knowledge.evidence;

import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import betterswing.editor.InvalidInputException;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import knowledge.Help;
import knowledge.ink.BinarizationSettings;
import knowledge.ink.Ink;
import knowledge.ink.InkLayer;
import knowledge.ink.InkEditor;
import knowledge.ink.LayeredImagePanel;
import knowledge.schema.Attribute;
import knowledge.schema.Schema;
import knowledge.schema.SchemaMigration;
import static knowledge.evidence.Describer.escape;



/**
 * Describes one evidence: the objects deduced from it next to its image
 * (zoomable, to read old handwriting), with the ink marked for their values.
 * Its name and type are entered when it's added, see
 * {@link NameAndTypePanel}: they're shown, and corrected only on purpose
 * with their own dialog.
 */
public class EvidencePanel extends JPanel implements EditorComponent<Evidence> {

    /** The next dialog opens like the last one was closed. */
    private static boolean openMaximised = false;
    /** Kept from one binarization to the next, also of the next evidence. */
    private static final BinarizationSettings BINARIZATION = new BinarizationSettings();

    private final Schema schema;
    private Evidence initial = null;
    /** name, image and type as shown, maybe corrected; its objects don't count */
    private Evidence info = null;
    private static final String INFO_EDIT_TIP = "<html>Corrects name, image and type of this evidence."
            + "<br>They were entered when it was added: correct only mistakes.</html>";

    private boolean editable = true;
    /** new evidence: name and type are entered first, without confirming them */
    private boolean adding = false;
    /** whether name and type of new evidence were entered */
    private boolean infoEntered = false;
    /** Bounds of the window before it was maximised, null if not. */
    private Rectangle normalBounds = null;
    /** Bounds the window got when maximised, null if not. */
    private Rectangle maximisedBounds = null;
    private Window window = null;

    private final JLabel lInfo = new JLabel();
    private final JButton btInfo = new JButton("✎");
    private final JButton btSave = new JButton("💾");
    private final JButton btMaximise = new JButton();
    private final LayeredImagePanel pImage = new LayeredImagePanel();
    private final InkLayer inkLayer = new InkLayer();
    /** the selected ink when it was last shown */
    private Ink shownInk = null;
    private final JLabel lNoImage = new JLabel("Not a readable image", JLabel.CENTER);
    private final JPanel pImageHolder = new JPanel(new BorderLayout());
    private final SnippetPanel pSnippet;



    /**
     * @param schema schema to describe the evidence with
     */
    public EvidencePanel(final Schema schema) throws NullPointerException {
        super(new BorderLayout());
        this.schema = Objects.requireNonNull(schema);
        pSnippet = new SnippetPanel(schema);
        pSnippet.setInkListener(this::showInk);
        pImage.getView().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent e) { //ink: go to its value
                if(SwingUtilities.isLeftMouseButton(e) && inkLayer.isVisible()) {
                    final Point pixel = pImage.viewToPixel(e.getPoint());
                    if(pixel != null) {
                        pSnippet.selectInkAt(pixel.x, pixel.y);
                    }
                }
            }
        });

        //file
        btInfo.setToolTipText(INFO_EDIT_TIP);
        btInfo.addActionListener(e -> onInfo());
        btSave.setToolTipText("Save the image as file");
        btSave.addActionListener(e -> ImageFiles.save(this,
                info!=null ? info.getName() : null, info!=null ? info.getImage() : null));
        btMaximise.addActionListener(e -> setMaximised(!isMaximised()));
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_F11, 0), "maximise");
        getActionMap().put("maximise", new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                setMaximised(!isMaximised());
            }
        });
        updateMaximiseButton();
        final JPanel pControls = new JPanel(new GridLayout(1, 0));
        pControls.add(btInfo);
        pControls.add(btSave);
        pControls.add(btMaximise);
        pControls.add(Help.button(Help.Topic.DESCRIBING));
        Help.install(this, Help.Topic.DESCRIBING);
        final JPanel pFile = new JPanel(new BorderLayout(4, 0));
        pFile.add(lInfo, BorderLayout.CENTER);
        pFile.add(pControls, BorderLayout.EAST);

        //the evidence itself: what it is, image
        final JPanel pLeft = new JPanel(new BorderLayout(0, 4));
        pLeft.add(pFile, BorderLayout.NORTH);
        pImageHolder.add(pImage, BorderLayout.CENTER);
        pLeft.add(pImageHolder, BorderLayout.CENTER);

        final JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, pLeft, pSnippet);
        split.setResizeWeight(0.6);
        split.setBorder(null);
        add(split, BorderLayout.CENTER);
        setBorder(BorderFactory.createEmptyBorder(6, 6, 0, 6));

        //big, but within the screen
        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setPreferredSize(new Dimension(Math.min(1300, screen.width * 85 / 100),
                                       Math.min(820, screen.height * 80 / 100)));
    }



    /** Follows the window it's put in: maximises it on opening if the last one was. */
    @Override
    public void addNotify() {
        super.addNotify();
        final Window ancestor = SwingUtilities.getWindowAncestor(this);
        if(ancestor != window) {
            window = ancestor;
            normalBounds = null;
            maximisedBounds = null;
            if(window != null) {
                window.addComponentListener(new ComponentAdapter() {
                    @Override
                    public void componentResized(final ComponentEvent e) {
                        updateMaximiseButton(); //resized by hand: not maximised anymore
                    }
                    @Override
                    public void componentMoved(final ComponentEvent e) {
                        updateMaximiseButton();
                    }
                });
                window.addWindowListener(new WindowAdapter() {
                    @Override
                    public void windowOpened(final WindowEvent e) {
                        if(openMaximised) {
                            setMaximised(true);
                        }
                        if(adding && !infoEntered) {
                            SwingUtilities.invokeLater(() -> onInfo());
                        }
                    }
                    @Override
                    public void windowClosed(final WindowEvent e) {
                        openMaximised = isMaximised();
                    }
                });
            }
        }
    }

    /** @return the usable area of the screen the window is on */
    private static Rectangle usableScreen(final Window window) {
        final GraphicsConfiguration screen = window.getGraphicsConfiguration();
        final Rectangle bounds = screen.getBounds();
        final Insets taskbar = Toolkit.getDefaultToolkit().getScreenInsets(screen);
        return new Rectangle(bounds.x + taskbar.left, bounds.y + taskbar.top,
                bounds.width - taskbar.left - taskbar.right,
                bounds.height - taskbar.top - taskbar.bottom);
    }

    /** @return whether the dialog was maximised and not moved or resized since */
    private boolean isMaximised() {
        return window!=null && window.getBounds().equals(maximisedBounds);
    }

    /**
     * Dialogs have no maximise button of the system: fills the screen or
     * restores the size before.
     */
    private void setMaximised(final boolean maximised) {
        if(window==null || maximised==isMaximised()) {
            return;
        }
        if(maximised) {
            normalBounds = window.getBounds();
            window.setBounds(usableScreen(window));
            maximisedBounds = window.getBounds(); //as the system took it
        } else {
            maximisedBounds = null;
            window.setBounds(normalBounds);
        }
        window.validate();
        updateMaximiseButton();
    }

    private void updateMaximiseButton() {
        final boolean maximised = isMaximised();
        btMaximise.setText(maximised ? "🗗" : "🗖");
        btMaximise.setToolTipText((maximised ? "Restore" : "Maximise") + " the dialog (F11)");
    }

    /** Name and type, as they were entered on adding. */
    private void showInfo(final Evidence evidence) {
        final StringBuilder html = new StringBuilder("<html><b>")
                .append(escape(Objects.toString(evidence.getName(), "unnamed")))
                .append("</b>");
        final StringBuilder tip = new StringBuilder("<html>");
        html.append(" &ndash; ").append(evidence.getType()!=null ? escape(evidence.getType())
                : "<font color=\"#777777\">no type</font>");
        final String values = Describer.values(evidence);
        if(!values.isEmpty()) {
            html.append(": ").append(escape(values));
        }
        tip.append("<b>").append(evidence.getType()!=null ? escape(evidence.getType()) : "No type")
           .append("</b>");
        for(final Map.Entry<String, Object> value : evidence.getValues().entrySet()) {
            tip.append("<br>").append(escape(value.getKey())).append(": ")
               .append(escape(Describer.formatValue(value.getValue())));
        }
        final StringJoiner missing = new StringJoiner(", ");
        for(final Attribute attribute : SchemaMigration.missing(schema, evidence)) {
            missing.add(attribute.getName());
        }
        if(missing.length() > 0) {
            html.append(" &ndash; <font color=\"#be0000\">without ")
                .append(escape(missing.toString())).append("</font>");
        }
        if(!adding && !NameAndTypePanel.changes(initial, evidence).isEmpty()) {
            html.append(" &ndash; <font color=\"#be0000\">corrected</font>");
        }
        lInfo.setText(html.append("</html>").toString());
        lInfo.setToolTipText(tip.append("</html>").toString());
    }

    /**
     * Enters name and type of new evidence, cancelling closes the dialog;
     * corrects those of stored evidence on purpose. Their dialog is over the
     * objects, beside the image.
     */
    private void onInfo() {
        if(!editable) {
            NameAndTypePanel.showViewDialog(pSnippet, schema, info);
            return;
        }
        final Confirmed<Evidence> entered = adding
                ? NameAndTypePanel.showCreateDialog(pSnippet, schema, info)
                : NameAndTypePanel.showCorrectDialog(pSnippet, schema, initial, info);
        if(entered.isPresent()) {
            infoEntered = true;
            final Image shown = info.getImage();
            info = entered.get();
            showInfo(info);
            if(!info.getImage().equals(shown)) {
                showImage(info.getImage());
            }
        } else if(adding && !infoEntered && window != null) {
            window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
        }
    }

    private void showImage(final Image image) {
        final BufferedImage decoded = ImageFiles.read(image);
        pImage.setImage(decoded);
        if(decoded != null) {
            pImage.addOverlay(inkLayer);
        }
        pSnippet.setInkEditing(decoded!=null ? this::editInk : null);
        showInk();
        pImageHolder.removeAll();
        pImageHolder.add(decoded!=null ? pImage : lNoImage, BorderLayout.CENTER);
        pImageHolder.revalidate();
        pImageHolder.repaint();
    }

    /** Shows the marked ink, the selected value's in its own color and in view. */
    private void showInk() {
        final Ink selected = pSnippet.getSelectedInk();
        inkLayer.setInk(pSnippet.getAllInk(), selected);
        if(selected!=null && !selected.equals(shownInk)) {
            final Rectangle visible = pImage.getVisiblePixels();
            final Rectangle bounds = selected.getBounds();
            if(visible==null || !visible.intersects(bounds)) {
                pImage.centerOn(bounds.getCenterX(), bounds.getCenterY());
            }
        }
        shownInk = selected;
    }

    /** Edits a value's ink in an {@link InkEditor}, starting where the image is shown here. */
    private void editInk(final String what, final Ink ink, final List<Ink> others, final Consumer<Ink> done) {
        final BufferedImage image = pImage.getImage();
        if(image == null) {
            return;
        }
        final InkEditor editor = new InkEditor(SwingUtilities.getWindowAncestor(this), image, BINARIZATION,
                what, ink, others, pImage.getVisiblePixels());
        editor.setVisible(true);
        if(editor.isConfirmed()) {
            done.accept(editor.getInk());
        }
    }

    /**
     * @param instanceId object to show in the form
     */
    public void selectInstance(final int instanceId) {
        pSnippet.setSelectedId(instanceId);
    }

    /**
     * @return id in the set evidence to id now, for the objects not removed;
     *         they differ after renumbering
     */
    public Map<Integer, Integer> getIdMapping() {
        return pSnippet.getIdMapping();
    }



    /** Name and type are corrected with ✎ when editing, shown with 👁 when viewing. */
    @Override
    public void setEditable(final boolean editable) {
        this.editable = editable;
        btInfo.setText(editable ? "✎" : "👁");
        btInfo.setToolTipText(!editable ? "Name and type of this evidence"
                : adding ? "Name and type" : INFO_EDIT_TIP);
        pSnippet.setEditable(editable);
    }

    @Override
    public boolean isDirty() {
        try {
            final Snippet snippet = pSnippet.get();
            if(adding) {
                return infoEntered || !snippet.getInstances().isEmpty();
            }
            return initial==null || !snippet.equals(initial.getSnippet())
                   || !NameAndTypePanel.changes(initial, info).isEmpty();
        } catch(final InvalidInputException ex) {
            return true;
        }
    }

    /** @return the evidence with the objects entered, and name and type as corrected */
    @Override
    public Evidence get() throws InvalidInputException {
        if(adding && !infoEntered) {
            throw new InvalidInputException("Enter name and type with ✎ first.", btInfo, null);
        }
        return info.withSnippet(pSnippet.get());
    }

    @Override
    public void set(final Evidence evidence) {
        initial = Objects.requireNonNull(evidence);
        info = evidence;
        showInfo(evidence);
        showImage(evidence.getImage());
        pSnippet.set(evidence.getSnippet());
    }



    /**
     * Adds evidence: name and type are entered first, in their dialog over
     * this one, then its objects.
     *
     * @param title e.g. "New evidence 2 of 5: scan.jpg"
     * @return the evidence, empty if cancelled
     */
    public static Confirmed<Evidence>
        showCreateDialog(final Component parent, final Schema schema,
                         final Evidence evidence, final String title) {
        final EvidencePanel panel = new EvidencePanel(schema);
        panel.adding = true;
        return EditorDialog.showCreateDialog(parent, title, panel, evidence);
    }

    public static void
        showViewDialog(final Component parent, final Schema schema,
                       final Evidence value) {
        EditorDialog.showViewDialog(parent, "View evidence: " + value,
                new EvidencePanel(schema), value);
    }
}
