package knowledge.ink;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import javax.swing.WindowConstants;
import javax.swing.text.DefaultFormatter;
import javax.swing.undo.UndoManager;
import knowledge.Help;



/**
 * Modal window marking the ink of one value on the image, with Paleography's
 * tools in a {@link Ribbon}: detect the ink in a rectangle or a lasso, pen
 * and eraser, fill, wand, erase an area and verify, every change undoable.
 * One tool is in use at any time, at first the hand moving the image. The ink
 * may lie in several places, e.g. a date whose year is in the page's header.
 * The other values' ink is shown too.
 *
 * <pre>
 * InkEditor editor = new InkEditor(owner, image, settings, "birth of #1 Person", ink, others, visible);
 * editor.setVisible(true);
 * if(editor.isConfirmed()) {
 *     ink = editor.getInk();
 * }
 * </pre>
 */
public class InkEditor extends JDialog {

    private static final Color ERASE_COLOR = new Color(255, 60, 0, 50);

    private final BufferedImage image;
    private final BinarizationSettings settings;
    private final String what;
    /** The value's ink, of the image's size. */
    private final Bitmap ink;
    private final Layer inkLayer;
    private final UndoManager history = new UndoManager();
    /** Makes every change of the ink an undoable edit. */
    private final BitmapRecorder recorder;
    private final LayeredImagePanel viewer;
    private final BrushTool brush;
    private final FillTool fillTool;
    private final WandTool wandTool;
    /** Erases inside or outside its outline. */
    private final LassoSelector eraseSelector;
    /** The image's values for the wand, of {@link #wandSource}; {@code null} until used. */
    private byte[] wandValues;
    private ValueSource wandSource;
    /** Created on first use, keeps its state when closed. */
    private RegionsDialog regionsDialog;
    /** Hints & results of the tools. */
    private final JLabel status = new JLabel(" ");

    private final JButton undoButton = Ribbon.command("Undo", ToolIcon.UNDO);
    private final JButton redoButton = Ribbon.command("Redo", ToolIcon.REDO);
    /** The tools: one is selected. */
    private final ButtonGroup tools = new ButtonGroup();
    /** Moves the image; the others change the ink. */
    private final JToggleButton handTool;
    private final JSpinner diameterSpinner;
    /** The diameter on a logarithmic scale. */
    private final JSlider diameterSlider = new JSlider(0, 100);

    private boolean confirmed = false;



    /**
     * @param settings Choices of binarizing, kept from one region to the next.
     * @param what Whose ink it is, e.g. "birth of #1 Person".
     * @param marked The value's ink so far, {@code null} if none.
     * @param others The other values' ink, shown for orientation.
     * @param shown The image pixels to show first, e.g. those shown beside
     *        the value; {@code null}: the whole image.
     */
    public InkEditor(final Window owner, final BufferedImage image, final BinarizationSettings settings,
            final String what, final Ink marked, final Collection<Ink> others, final Rectangle shown) {
        super(owner, "Ink of " + what, ModalityType.APPLICATION_MODAL);
        this.image = image;
        this.settings = settings;
        this.what = what;
        ink = new Bitmap(image.getWidth(), image.getHeight());
        if(marked != null) {
            draw(marked);
        }

        viewer = new LayeredImagePanel(image);
        final InkLayer otherLayer = new InkLayer();
        otherLayer.setName("Other values");
        otherLayer.setInk(others, null);
        viewer.addOverlay(otherLayer);
        inkLayer = new Layer("Ink", ink.createImage(InkLayer.SELECTED_COLOR));
        inkLayer.setOpacity(settings.getOpacity());
        viewer.addOverlay(inkLayer);
        recorder = new BitmapRecorder(ink, inkLayer::contentChanged, edit -> {
            history.addEdit(edit);
            updateUndo();
        });

        final Consumer<String> showStatus = text -> status.setText(" " + text);
        final RectangleSelector rectangleSelector = new RectangleSelector(viewer, this::detect);
        final LassoSelector lassoSelector = new LassoSelector(viewer, RectangleSelector.FILL_COLOR, false,
                (outline, inside) -> detect(outline));
        brush = new BrushTool(viewer, recorder, inkLayer);
        fillTool = new FillTool(viewer, recorder, inkLayer, showStatus);
        wandTool = new WandTool(viewer, recorder, inkLayer, this::getWandValues,
                settings::isSourceBrightForeground, showStatus);
        eraseSelector = new LassoSelector(viewer, ERASE_COLOR, true, this::erase);

        diameterSpinner = new JSpinner(new SpinnerNumberModel(brush.getDiameter(),
                BrushTool.MIN_DIAMETER, BrushTool.MAX_DIAMETER, 1));
        // While typing already: the image is clicked next
        ((DefaultFormatter)((JSpinner.DefaultEditor)diameterSpinner.getEditor()).getTextField().getFormatter())
                .setCommitsOnValidEdit(true);
        diameterSpinner.addChangeListener(e -> diameterChanged());
        diameterSlider.addChangeListener(e -> {
            if(diameterSlider.getValue() != toSlider(brush.getDiameter())) {
                diameterSpinner.setValue(toDiameter(diameterSlider.getValue()));
            }
        });
        diameterChanged();

        handTool = tool("Hand", ToolIcon.HAND, 'H',
                "Drag to move the image, turn the wheel to zoom.<br>"
                + "With any other tool: hold Space and drag, or drag with the middle button.",
                "Drag to move the image · wheel: zoom · to start, choose Rectangle or Lasso and drag around the ink",
                on -> viewer.getView().setCursor(on ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : null));
        final Ribbon ribbon = new Ribbon();
        ribbon.addGroup("History", undoButton, redoButton);
        ribbon.addGroup("View", handTool);
        ribbon.addGroup("Detect ink",
                tool("Rectangle", ToolIcon.RECTANGLE, 'R',
                        "Drag a rectangle around writing: its ink is detected,<br>replacing what was marked in it.",
                        "Drag a rectangle around the writing to detect its ink",
                        rectangleSelector::setActive),
                tool("Lasso", ToolIcon.LASSO, 'L',
                        "Draw around writing by hand: the ink inside is detected,<br>"
                        + "what is outside, e.g. a neighbouring word, stays as it is.",
                        "Draw around the writing to detect its ink · the outline closes itself · Esc cancels",
                        lassoSelector::setActive));
        ribbon.addGroup("Draw",
                tool("Pen", ToolIcon.PEN, 'P',
                        "Draws ink; the right button erases.<br>Shift + click: a straight line from the last stroke.",
                        "Drag to draw ink · right button: erase · Shift + click: straight line · [ ]: size",
                        on -> setBrushMode(BrushTool.Mode.PEN, on)),
                tool("Eraser", ToolIcon.ERASER, 'E',
                        "Erases ink; the right button draws.<br>Shift + click: a straight line from the last stroke.",
                        "Drag to erase ink · right button: draw · Shift + click: straight line · [ ]: size",
                        on -> setBrushMode(BrushTool.Mode.ERASER, on)),
                createSizePanel());
        ribbon.addGroup("Correct",
                tool("Fill", ToolIcon.FILL, 'F',
                        "Click paper enclosed by ink: fills it.<br>Click ink: erases the whole connected piece.",
                        "Click enclosed paper: fill · click ink: erase the piece",
                        fillTool::setActive),
                tool("Wand", ToolIcon.WAND, 'W',
                        "Adds a faint stroke: press on it, drag right for more, release.<br>"
                        + "The right button erases ink of that shade. Only within the visible part.",
                        "Press on a faint stroke, drag → for more, release · right button: erase",
                        wandTool::setActive),
                tool("Erase area", ToolIcon.ERASE_AREA, 'X',
                        "Draw around ink to erase it, e.g. a neighbouring word or a stain.<br>"
                        + "With the right button everything outside is erased.",
                        "Draw around ink to erase it · right button: erase everything outside · Esc cancels",
                        eraseSelector::setActive));
        final JButton verifyButton = Ribbon.command("Verify", ToolIcon.VERIFY);
        verifyButton.setToolTipText("<html><b>Verify</b><br>Counts the ink's pieces by size, to find and remove specks,"
                + "<br>or the holes in it, to fill small gaps.</html>");
        verifyButton.addActionListener(e -> verify());
        ribbon.addGroup("Check", verifyButton);
        undoButton.addActionListener(e -> undo());
        redoButton.addActionListener(e -> redo());
        viewer.setToolBarBelow();

        final JButton okButton = new JButton("OK");
        okButton.setToolTipText("Take this ink for " + what);
        okButton.addActionListener(e -> confirm());
        final JButton cancelButton = new JButton("Cancel");
        cancelButton.setToolTipText("Discard the changes");
        cancelButton.addActionListener(e -> cancel());
        final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(Help.button(Help.Topic.INK));
        buttons.add(okButton);
        buttons.add(cancelButton);
        final JPanel south = new JPanel(new BorderLayout());
        south.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
        south.add(status, BorderLayout.CENTER);
        south.add(buttons, BorderLayout.EAST);

        final JPanel content = new JPanel(new BorderLayout());
        content.add(ribbon, BorderLayout.NORTH);
        content.add(viewer, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        setContentPane(content);
        installKeys();
        Help.install(getRootPane(), Help.Topic.INK);

        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(final WindowEvent e) {
                if(shown != null && !shown.isEmpty()) {
                    final Rectangle size = viewer.getView().getVisibleRect();
                    viewer.setZoom(Math.min((double)size.width / shown.width, (double)size.height / shown.height));
                    viewer.centerOn(shown.getCenterX(), shown.getCenterY());
                }
                viewer.getView().requestFocusInWindow();
            }

            @Override
            public void windowClosing(final WindowEvent e) {
                cancel();
            }
        });
        history.setLimit(1000);
        updateUndo();
        handTool.setSelected(true);

        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize((int)(screen.width * 90L / 100), (int)(screen.height * 90L / 100));
        setLocationRelativeTo(owner);
    }

    /** Sets the ink's pixels within the image. */
    private void draw(final Ink marked) {
        final Rectangle bounds = marked.getBounds();
        final Bitmap pixels = marked.toBitmap();
        for(int y=Math.max(0, -bounds.y); y<pixels.getHeight() && bounds.y + y < ink.getHeight(); y++) {
            for(int x=Math.max(0, -bounds.x); x<pixels.getWidth() && bounds.x + x < ink.getWidth(); x++) {
                if(pixels.get(x, y)) {
                    ink.set(bounds.x + x, bounds.y + y, true);
                }
            }
        }
    }



    /** @return If OK was chosen. */
    public boolean isConfirmed() {
        return confirmed;
    }

    /** @return The ink marked, {@code null} if none. */
    public Ink getInk() {
        return Ink.of(ink, 0, 0);
    }



    /**
     * @param key Selects the tool while the image has the focus.
     * @param hint Shown in the status line while it's selected.
     * @param activate Gets if the tool is in use; the one before is told
     *        first, so it releases the image before this one takes it.
     */
    private JToggleButton tool(final String name, final Icon icon, final char key, final String description,
            final String hint, final Consumer<Boolean> activate) {
        final JToggleButton button = Ribbon.tool(name, icon);
        button.setToolTipText(Ribbon.toolTip(name, String.valueOf(key), description));
        button.addItemListener(e -> {
            activate.accept(button.isSelected());
            if(button.isSelected()) {
                status.setText(" " + hint);
            }
        });
        tools.add(button);
        bindKey(name, () -> button.setSelected(true), key, Character.toLowerCase(key));
        return button;
    }

    /** The brush size, as a number and with a slider. */
    private JPanel createSizePanel() {
        final String toolTip = Ribbon.toolTip("Size", "[ smaller, ] larger",
                "Diameter of pen & eraser in pixels of the image.");
        final JPanel number = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        number.setOpaque(false);
        number.add(new JLabel("Size"));
        number.add(diameterSpinner);
        number.add(new JLabel("px"));
        ((JSpinner.DefaultEditor)diameterSpinner.getEditor()).getTextField().setToolTipText(toolTip);
        diameterSpinner.setToolTipText(toolTip);
        diameterSlider.setToolTipText(toolTip);
        diameterSlider.setOpaque(false);
        diameterSlider.setFocusable(false);
        diameterSlider.setPreferredSize(new Dimension(number.getPreferredSize().width,
                diameterSlider.getPreferredSize().height));
        final JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 2));
        panel.add(number, BorderLayout.NORTH);
        panel.add(diameterSlider, BorderLayout.CENTER);
        return panel;
    }

    private void diameterChanged() {
        brush.setDiameter((Integer)diameterSpinner.getValue());
        if(toDiameter(diameterSlider.getValue()) != brush.getDiameter()) {
            diameterSlider.setValue(toSlider(brush.getDiameter()));
        }
    }

    private int toDiameter(final int slider) {
        return (int)Math.round(Math.pow(BrushTool.MAX_DIAMETER, slider / (double)diameterSlider.getMaximum()));
    }

    private int toSlider(final int diameter) {
        return (int)Math.round(diameterSlider.getMaximum() * Math.log(diameter) / Math.log(BrushTool.MAX_DIAMETER));
    }

    private void setBrushMode(final BrushTool.Mode mode, final boolean on) {
        if(on) {
            brush.setMode(mode);
        } else if(brush.getMode() == mode) {
            brush.setMode(null);
        }
    }

    /**
     * On the image: [ and ] change the brush size. In the whole window:
     * Escape goes back to the hand, then closes; Ctrl + Z undoes, Ctrl + Y
     * and Ctrl + Shift + Z redo.
     */
    private void installKeys() {
        bindKey("smallerBrush", () -> stepDiameter(-1), '[');
        bindKey("largerBrush", () -> stepDiameter(+1), ']');
        installUndoKeys(getRootPane());
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "escape");
        getRootPane().getActionMap().put("escape", LayeredImagePanel.createAction("escape", null, () -> {
            if(!isIdle()) {
                return;
            }
            if(handTool.isSelected()) {
                cancel();
            } else {
                handTool.setSelected(true);
            }
        }));
    }

    /** Ctrl + Z, Ctrl + Y and Ctrl + Shift + Z anywhere in a window. */
    private void installUndoKeys(final JRootPane rootPane) {
        final InputMap keys = rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK), "undo");
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK), "redo");
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK), "redo");
        rootPane.getActionMap().put("undo", LayeredImagePanel.createAction("undo", null, this::undo));
        rootPane.getActionMap().put("redo", LayeredImagePanel.createAction("redo", null, this::redo));
    }

    /** Runs it when one of the characters is typed on the image. */
    private void bindKey(final String name, final Runnable runnable, final char... typed) {
        for(final char c : typed) {
            viewer.getView().getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(c), name);
        }
        viewer.getView().getActionMap().put(name, LayeredImagePanel.createAction(name, null, runnable));
    }

    /** Steps the diameter by about 10 %, at least 1 px. */
    private void stepDiameter(final int direction) {
        final int diameter = (Integer)diameterSpinner.getValue();
        final int step = Math.max(1, diameter / 10);
        diameterSpinner.setValue(Math.max(BrushTool.MIN_DIAMETER,
                Math.min(BrushTool.MAX_DIAMETER, diameter + direction * step)));
    }

    /** @return The image's values as binarized (channel or ink colors), for the wand; cached. */
    private byte[] getWandValues() {
        final ValueSource source = settings.getSource();
        if(wandValues == null || !source.equals(wandSource)) {
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            try {
                wandValues = Thresholder.values(image, source);
                wandSource = source;
            } finally {
                setCursor(null);
            }
        }
        return wandValues;
    }



    /** @return If nothing is changing the ink right now (e.g. a brush stroke). */
    private boolean isIdle() {
        return !recorder.isRecording() && !brush.isStroking() && !wandTool.isBusy() && !eraseSelector.isDrawing();
    }

    private void undo() {
        if(isIdle() && history.canUndo()) {
            history.undo();
            updateUndo();
        }
    }

    private void redo() {
        if(isIdle() && history.canRedo()) {
            history.redo();
            updateUndo();
        }
    }

    private void updateUndo() {
        undoButton.setEnabled(history.canUndo());
        redoButton.setEnabled(history.canRedo());
        undoButton.setToolTipText(history.getUndoPresentationName() + " (Ctrl + Z)");
        redoButton.setToolTipText(history.getRedoPresentationName() + " (Ctrl + Y)");
    }

    private void detect(final Rectangle rectangle) {
        final Bitmap all = new Bitmap(rectangle.width, rectangle.height);
        all.invert();
        detect(rectangle, all);
    }

    private void detect(final List<Point2D.Double> outline) {
        final Bitmap inside = LassoSelector.mask(outline, image.getWidth(), image.getHeight());
        final Rectangle region = inside.bounds();
        if(region != null) {
            detect(region, inside.crop(region));
        }
    }

    /**
     * Detects the ink of a region in a modal dialog; on OK it replaces the
     * ink marked there (one undoable edit).
     *
     * @param selected The pixels of the region that count, of its size.
     */
    private void detect(final Rectangle region, final Bitmap selected) {
        if(!isIdle()) {
            return;
        }
        recorder.begin();
        try {
            final BinarizeDialog dialog;
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            try {
                dialog = new BinarizeDialog(this, image, region, selected, ink, settings, what);
            } finally {
                setCursor(null);
            }
            dialog.setVisible(true);
            if(dialog.isConfirmed()) {
                inkLayer.setOpacity(settings.getOpacity());
                inkLayer.setVisible(true);
                inkLayer.contentChanged();
            }
        } finally {
            recorder.end("Detect ink");
        }
    }

    /** Erases the ink inside or outside an outline, as one undoable edit. */
    private void erase(final List<Point2D.Double> outline, final boolean inside) {
        if(!isIdle()) {
            return;
        }
        final Bitmap area = LassoSelector.mask(outline, ink.getWidth(), ink.getHeight());
        final long before = ink.count();
        recorder.begin();
        if(inside) {
            ink.andNot(area);
        } else {
            ink.and(area);
        }
        recorder.end(inside ? "Erase area" : "Erase outside area");
        inkLayer.contentChanged();
        status.setText(String.format(Locale.ROOT, " Erased %,d px %s", before - ink.count(),
                inside ? "inside" : "outside"));
    }

    private void verify() {
        if(regionsDialog == null) {
            regionsDialog = new RegionsDialog(this, viewer, recorder, inkLayer);
            installUndoKeys(regionsDialog.getRootPane());
            // Top right of the image, covering as little of it as possible
            regionsDialog.setLocation(getX() + getWidth() - regionsDialog.getWidth() - 24,
                    viewer.getLocationOnScreen().y + 8);
        }
        regionsDialog.setVisible(true);
        regionsDialog.toFront();
    }

    private void confirm() {
        if(!isIdle()) {
            return;
        }
        confirmed = true;
        close();
    }

    /** Closes without taking the ink, after asking if it was changed. */
    private void cancel() {
        if(!isIdle()) {
            return;
        }
        if(history.canUndo() && JOptionPane.showConfirmDialog(this, "Discard the changes of the ink of " + what + "?",
                "Ink of " + what, JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE)
                != JOptionPane.OK_OPTION) {
            return;
        }
        close();
    }

    private void close() {
        if(regionsDialog != null) {
            regionsDialog.dispose();
        }
        dispose();
    }
}
