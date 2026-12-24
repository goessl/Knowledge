package knowledge.evidence;

import betterswing.blobs.ImmutableFileBlob;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import betterswing.editor.InvalidInputException;
import betterswing.localdate.NullableLocalDateField;
import betterswing.localdate.NullableLocalDateFormatter;
import betterswing.text.NullableTextField;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsConfiguration;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.HierarchyEvent;
import java.text.ParseException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import knowledge.Help;
import knowledge.schema.Attribute;
import knowledge.schema.Primitive;
import knowledge.schema.Schema;
import knowledge.schema.SchemaMigration;
import knowledge.schema.Type;



/**
 * What an evidence is: its name, image and evidence type with the type's
 * values, a form like the object form; the image is shown in the evidence
 * dialog behind it. Required attributes ({@code Text!}) are marked and must
 * be entered. Below them the evidence's own attributes, those its type
 * hasn't got, e.g. a note only this evidence has: added with
 * "＋ Attribute…", without changing the schema. Nothing is filled in or
 * suggested: everything is read from the evidence.
 * <p>
 * They are entered completely when the evidence is added and corrected later
 * only on purpose ({@link #showCorrectDialog}): the knowledge deduced from the
 * evidence relies on them.
 */
public class NameAndTypePanel extends JPanel implements EditorComponent<Evidence> {

    private static final Object NONE = new Object() {
        @Override
        public String toString() {
            return "None";
        }
    };



    /** Reads a value field. */
    private interface ValueReader {
        /**
         * @param strict whether invalid input is an error, else it counts as
         *        missing
         */
        Object read(boolean strict) throws InvalidInputException;
    }

    private static final class ValueRow {
        final String name;
        final boolean required;
        /** whether it's one of the evidence's own attributes, not its type's */
        final boolean own;
        final JComponent component;
        final ValueReader reader;

        ValueRow(final String name, final boolean required, final boolean own,
                 final JComponent component, final ValueReader reader) {
            this.name = name;
            this.required = required;
            this.own = own;
            this.component = component;
            this.reader = reader;
        }
    }



    private final Schema schema;
    private Evidence initial = null;
    /** the image shown behind, null until {@link #set} */
    private Image image = null;

    private final JTextField tfName = new JTextField(20);
    private final JButton btLoad = new JButton("📂");
    /** load and help, only when editing */
    private final JPanel pButtons = new JPanel(new GridLayout(1, 0));
    private final JPanel pName = new JPanel(new BorderLayout(4, 0));
    private final JComboBox<Object> cbType;
    private final JPanel pForm = new JPanel(new GridBagLayout());
    private final List<ValueRow> rows = new ArrayList<>();
    /** values entered per type while the dialog is open: switching back keeps them */
    private final Map<String, Map<String, Object>> entered = new HashMap<>();
    /** the evidence's own attributes, those the shown type hasn't got, in their order: Text or Date */
    private final Map<String, Primitive> own = new LinkedHashMap<>();
    /** the values of the own attributes; they stay when the type changes */
    private final Map<String, Object> ownValues = new HashMap<>();
    /** attribute whose field gets the focus when the form is shown next */
    private String focusAttribute = null;
    /** a {@link Type} or {@link #NONE} */
    private Object shownType = NONE;
    private boolean editable = true;
    private boolean adjusting = false;



    /**
     * @param schema schema with the evidence types
     */
    public NameAndTypePanel(final Schema schema) throws NullPointerException {
        super(new BorderLayout());
        this.schema = Objects.requireNonNull(schema);

        tfName.setToolTipText("File name");
        btLoad.setToolTipText("Load another image");
        btLoad.addActionListener(e -> {
            for(final ImmutableFileBlob file : ImageFiles.chooseImages(this, false)) {
                tfName.setText(Objects.toString(file.getFileName(), ""));
                image = Image.of(file);
            }
        });
        pButtons.add(btLoad);
        pButtons.add(Help.button(Help.Topic.ADDING));
        pName.add(tfName, BorderLayout.CENTER);
        pName.add(pButtons, BorderLayout.EAST);

        final DefaultComboBoxModel<Object> model = new DefaultComboBoxModel<>();
        model.addElement(NONE);
        for(final Type type : schema.getEvidenceTypes()) {
            model.addElement(type);
        }
        cbType = new JComboBox<>(model);
        cbType.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list,
                    final Object value, final int index,
                    final boolean isSelected, final boolean cellHasFocus) {
                return super.getListCellRendererComponent(list,
                        value instanceof Type ? ((Type)value).getName() : String.valueOf(value),
                        index, isSelected, cellHasFocus);
            }
        });
        cbType.setToolTipText(schema.getEvidenceTypes().isEmpty()
                ? "Define evidence types in the schema to describe what evidence is"
                : "What this evidence is");
        cbType.addActionListener(e -> {
            if(!adjusting) {
                final Object chosen = cbType.getSelectedItem();
                chooseType(shownType); //until what's shown is valid
                if(checkShown()) {
                    chooseType(chosen);
                    showType(chosen);
                }
            }
        });
        add(pForm, BorderLayout.NORTH);
        showType(NONE);
    }



    /** Adds a label and its component as the next row of the form. */
    private static void addRow(final JPanel form, final GridBagConstraints c,
                               final JComponent label, final JComponent component) {
        c.gridx = 0;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        form.add(label, c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(component, c);
        ++c.gridy;
    }

    /** Chooses the type in the combo box only. */
    private void chooseType(final Object typeItem) {
        adjusting = true;
        try {
            cbType.setSelectedItem(typeItem);
        } finally {
            adjusting = false;
        }
    }

    /** @return whether the shown values are valid, else the user was told */
    private boolean checkShown() {
        try {
            readChecked(true);
            return true;
        } catch(final InvalidInputException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid input", JOptionPane.ERROR_MESSAGE);
            ex.getComponent().requestFocusInWindow();
            return false;
        }
    }

    /** Keeps the shown values for switching back and for the own attributes. */
    private void remember() {
        final Map<String, Object> typeValues = new HashMap<>();
        for(final ValueRow row : rows) {
            final Object value;
            try {
                value = row.reader.read(false);
            } catch(final InvalidInputException ex) { //only when strict
                throw new IllegalStateException(ex);
            }
            if(row.own) {
                ownValues.put(row.name, value);
            } else if(value != null) {
                typeValues.put(row.name, value);
            }
        }
        if(shownType instanceof Type) {
            entered.put(((Type)shownType).getName(), typeValues);
        }
    }

    /** Shows the type chosen: own attributes it has are its attributes now. */
    private void showType(final Object typeItem) {
        remember();
        shownType = typeItem;
        if(typeItem instanceof Type) {
            final Type type = (Type)typeItem;
            final Map<String, Object> values = entered.computeIfAbsent(type.getName(), t -> new HashMap<>());
            for(final String attribute : new ArrayList<>(own.keySet())) {
                if(type.getAttribute(attribute) != null) {
                    own.remove(attribute);
                    final Object value = ownValues.remove(attribute);
                    if(!Attribute.isMissing(value)) {
                        values.put(attribute, value);
                    }
                }
            }
        }
        showForm();
    }

    /**
     * Shows the name and the form of the shown type: one row per attribute,
     * then the evidence's own attributes. Viewing shows only the values the
     * evidence has, like the object form.
     */
    private void showForm() {
        rows.clear();
        pForm.removeAll();
        final GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 6, 3, 6);
        c.anchor = GridBagConstraints.LINE_START;
        c.gridy = 0;
        addRow(pForm, c, new JLabel("Name"), pName);
        if(editable) {
            addRow(pForm, c, new JLabel("Type"), cbType);
        } else if(shownType instanceof Type) {
            final JTextField tfType = new JTextField(((Type)shownType).getName());
            tfType.setEditable(false);
            addRow(pForm, c, new JLabel("Type"), tfType);
        }
        if(shownType instanceof Type) {
            final Type type = (Type)shownType;
            final Map<String, Object> values = entered.getOrDefault(type.getName(),
                    Collections.<String, Object>emptyMap());
            for(final Attribute attribute : type.getAttributes()) {
                final Object value = values.get(attribute.getName());
                if(!editable && Attribute.isMissing(value)) {
                    continue; //a summary: what the evidence states
                }
                final boolean marked = editable && attribute.isRequired();
                final JLabel label = new JLabel(attribute.getName() + (marked ? " *" : ""));
                //a value of another kind, e.g. text after the attribute became a date, stays as it is
                final Primitive kind = value!=null ? Primitive.ofValue(value)
                        : attribute.getPrimitive()==Primitive.DATE ? Primitive.DATE : Primitive.TEXT;
                label.setToolTipText(attribute.describe() + (attribute.accepts(value) ? ""
                        : ", but the value is " + kind.toString().toLowerCase(Locale.ROOT)));
                if(marked) {
                    label.setFont(label.getFont().deriveFont(Font.BOLD));
                }
                final ValueRow row = createRow(attribute.getName(), kind, value, attribute.isRequired(), false);
                label.setLabelFor(row.component);
                rows.add(row);
                addRow(pForm, c, label, row.component);
            }
        }

        JComponent focus = null;
        boolean separated = rows.isEmpty();
        for(final Map.Entry<String, Primitive> attribute : own.entrySet()) {
            final String name = attribute.getKey();
            final Object value = ownValues.get(name);
            if(!editable && Attribute.isMissing(value)) {
                continue;
            }
            if(!separated) { //the type's attributes above a line
                separated = true;
                c.gridx = 0;
                c.gridwidth = 2;
                c.fill = GridBagConstraints.HORIZONTAL;
                pForm.add(new JSeparator(), c);
                c.gridwidth = 1;
                ++c.gridy;
            }
            final JLabel label = new JLabel(name);
            label.setToolTipText(attribute.getValue() + ", this evidence's own: its type hasn't got it");
            final ValueRow row = createRow(name, attribute.getValue(), value, false, true);
            label.setLabelFor(row.component);
            rows.add(row);
            JComponent component = row.component;
            if(editable) {
                final JButton btRemove = smallButton("－", "Remove the attribute " + name);
                btRemove.addActionListener(e -> onRemoveAttribute(name));
                component = new JPanel(new BorderLayout(4, 0));
                component.add(row.component, BorderLayout.CENTER);
                component.add(btRemove, BorderLayout.EAST);
            }
            addRow(pForm, c, label, component);
            if(name.equals(focusAttribute)) {
                focus = row.component;
            }
        }
        focusAttribute = null;
        if(editable) {
            final JButton btAttribute = smallButton("＋ Attribute…",
                    "Add an attribute the type hasn't got, to this evidence only");
            btAttribute.addActionListener(e -> onAddAttribute());
            c.gridx = 1;
            c.fill = GridBagConstraints.NONE;
            pForm.add(btAttribute, c);
        }
        pForm.revalidate();
        pForm.repaint();
        fitWindow();
        if(focus != null) {
            SwingUtilities.invokeLater(focus::requestFocusInWindow);
        }
    }

    private static JButton smallButton(final String text, final String toolTip) {
        final JButton button = new JButton(text);
        button.setMargin(new Insets(1, 4, 1, 4));
        button.setToolTipText(toolTip);
        return button;
    }

    /** Asks for the name and kind of an attribute of this evidence only, not of its type. */
    private void onAddAttribute() {
        if(!checkShown()) {
            return;
        }
        final JTextField tfAttribute = new JTextField(18);
        final JComboBox<Primitive> cbKind = new JComboBox<>(Primitive.values());
        cbKind.setToolTipText("What its value is");
        final JPanel panel = new JPanel(new GridBagLayout());
        final GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 2, 2, 6);
        c.anchor = GridBagConstraints.LINE_START;
        c.gridy = 0; //addRow counts the rows from here
        addRow(panel, c, new JLabel("Name"), tfAttribute);
        addRow(panel, c, new JLabel("Value"), cbKind);
        tfAttribute.addHierarchyListener(e -> { //JOptionPane focuses its buttons
            if((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED)!=0 && tfAttribute.isShowing()) {
                SwingUtilities.invokeLater(tfAttribute::requestFocusInWindow);
            }
        });
        final String title = "Add attribute to " + (tfName.getText().isEmpty() ? "the evidence" : tfName.getText());
        while(JOptionPane.showConfirmDialog(this, panel, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            final String name = tfAttribute.getText().trim();
            final boolean taken = own.containsKey(name) || shownType instanceof Type
                    && ((Type)shownType).getAttribute(name) != null;
            if(Schema.isAttributeName(name) && !taken) {
                remember();
                own.put(name, (Primitive)cbKind.getSelectedItem());
                focusAttribute = name;
                showForm();
                return;
            }
            JOptionPane.showMessageDialog(this, taken ? "The evidence already has an attribute " + name + "."
                    : Schema.NAME_RULE, title, JOptionPane.WARNING_MESSAGE);
        }
    }

    private void onRemoveAttribute(final String attribute) {
        if(!checkShown()) {
            return;
        }
        remember();
        own.remove(attribute);
        ownValues.remove(attribute);
        showForm();
    }

    /**
     * The dialog follows the form when another type is chosen: as high as the
     * form, at least as wide, and on the screen.
     */
    private void fitWindow() {
        final Window window = SwingUtilities.getWindowAncestor(this);
        if(window==null || !window.isShowing() || !editable) {
            return;
        }
        final Dimension preferred = window.getPreferredSize();
        final Rectangle bounds = window.getBounds();
        bounds.width = Math.max(bounds.width, preferred.width);
        bounds.height = preferred.height;
        final GraphicsConfiguration screen = window.getGraphicsConfiguration();
        final Insets taskbar = Toolkit.getDefaultToolkit().getScreenInsets(screen);
        final Rectangle usable = screen.getBounds();
        usable.x += taskbar.left;
        usable.y += taskbar.top;
        usable.width -= taskbar.left + taskbar.right;
        usable.height -= taskbar.top + taskbar.bottom;
        bounds.x = Math.max(usable.x, Math.min(bounds.x, usable.x + usable.width - bounds.width));
        bounds.y = Math.max(usable.y, Math.min(bounds.y, usable.y + usable.height - bounds.height));
        window.setBounds(bounds);
        window.validate();
    }

    /** @param kind Text or Date, whatever the attribute says: the value's kind if there is one */
    private ValueRow createRow(final String name, final Primitive kind, final Object value,
                               final boolean required, final boolean own) {
        if(kind == Primitive.DATE) {
            final NullableLocalDateField df = new NullableLocalDateField(
                    value instanceof LocalDate ? (LocalDate)value : null);
            df.setToolTipText("dd.MM.yyyy" + (required ? ", required" : ", empty if unknown"));
            df.setEditable(editable);
            final NullableLocalDateFormatter quiet = new NullableLocalDateFormatter();
            return new ValueRow(name, required, own, df, strict -> {
                if(strict) {
                    try {
                        return df.get();
                    } catch(final InvalidInputException ex) {
                        throw new InvalidInputException("Invalid date for the evidence's "
                                + name + ", use dd.MM.yyyy", df, ex);
                    }
                }
                try {
                    return quiet.stringToValue(df.getText());
                } catch(final ParseException ex) {
                    return null;
                }
            });
        }
        final NullableTextField tf = new NullableTextField(value instanceof String ? (String)value : null, 14);
        tf.setEditable(editable);
        if(required) {
            tf.setToolTipText("Required");
        }
        return new ValueRow(name, required, own, tf, strict -> tf.get());
    }

    /** @return the shown values, null ones left out; invalid dates count as missing */
    private Map<String, Object> read() {
        try {
            return readChecked(false);
        } catch(final InvalidInputException ex) { //only when strict
            throw new IllegalStateException(ex);
        }
    }

    private Map<String, Object> readChecked(final boolean strict) throws InvalidInputException {
        final Map<String, Object> values = new LinkedHashMap<>();
        for(final ValueRow row : rows) {
            final Object value = row.reader.read(strict);
            if(value != null) {
                values.put(row.name, value);
            }
        }
        return values;
    }

    /** @param values the shown values: of the shown type's attributes and the own ones */
    private Evidence entered(final Map<String, Object> values) {
        return initial.withName(tfName.getText().trim().isEmpty() ? null : tfName.getText()).withImage(image)
                .withType(shownType instanceof Type ? ((Type)shownType).getName() : null, values);
    }



    /** Viewing shows only what the evidence has, like the object form. */
    @Override
    public void setEditable(final boolean editable) {
        remember();
        this.editable = editable;
        tfName.setEditable(editable);
        pButtons.setVisible(editable);
        showForm();
    }

    /** Compares without checking required values: incomplete isn't changed. */
    @Override
    public boolean isDirty() {
        if(initial==null || image==null) {
            return false;
        }
        return !entered(read()).equals(initial);
    }

    /**
     * @return the evidence with the entered name, image, type and values; its
     *         objects as they were set
     * @throws InvalidInputException if a date is invalid or a required value
     *         is missing
     */
    @Override
    public Evidence get() throws InvalidInputException {
        final Evidence evidence = entered(readChecked(true));
        for(final ValueRow row : rows) {
            if(row.required && Attribute.isMissing(evidence.getValues().get(row.name))) {
                throw new InvalidInputException("Enter the " + row.name + " of the "
                        + evidence.getType() + ": it's required. If the evidence doesn't state it, "
                        + "choose another type or make the attribute optional in the schema.",
                        row.component, null);
            }
        }
        return evidence;
    }

    /** Shows the evidence fitted to the schema's evidence types. */
    @Override
    public void set(final Evidence evidence) {
        initial = Objects.requireNonNull(evidence);
        tfName.setText(Objects.toString(evidence.getName(), ""));
        image = evidence.getImage();
        entered.clear();
        own.clear();
        ownValues.clear();
        rows.clear();
        shownType = NONE;
        final Evidence fitted = SchemaMigration.conform(schema, evidence, null);
        final Type type = fitted.getType()!=null ? schema.getEvidenceType(fitted.getType()) : null;
        final Map<String, Object> typeValues = new HashMap<>();
        for(final Map.Entry<String, Object> value : fitted.getValues().entrySet()) {
            if(type!=null && type.getAttribute(value.getKey())!=null) {
                typeValues.put(value.getKey(), value.getValue());
            } else {
                own.put(value.getKey(), Primitive.ofValue(value.getValue()));
                ownValues.put(value.getKey(), value.getValue());
            }
        }
        Object item = NONE;
        if(type != null) {
            entered.put(type.getName(), typeValues);
            item = type;
        }
        chooseType(item);
        showType(item);
    }



    /**
     * @return the differences for the user, e.g. "page: 12 → 13", empty if
     *         there are none
     */
    public static List<String> changes(final Evidence before, final Evidence after) {
        final List<String> changes = new ArrayList<>();
        if(!Objects.equals(before.getName(), after.getName())) {
            changes.add("Name: " + text(before.getName()) + " → " + text(after.getName()));
        }
        if(!before.getImage().equals(after.getImage())) {
            changes.add("Image: replaced by another one");
        }
        if(!Objects.equals(before.getType(), after.getType())) {
            changes.add("Type: " + text(before.getType()) + " → " + text(after.getType()));
        }
        final Set<String> attributes = new LinkedHashSet<>(before.getValues().keySet());
        attributes.addAll(after.getValues().keySet());
        for(final String attribute : attributes) {
            final Object a = before.getValues().get(attribute);
            final Object b = after.getValues().get(attribute);
            if(!Objects.equals(a, b)) {
                changes.add(attribute + ": " + value(a) + " → " + value(b));
            }
        }
        return changes;
    }

    private static String text(final String s) {
        return s!=null && !s.isEmpty() ? s : "—";
    }

    private static String value(final Object value) {
        return value!=null ? '"' + Describer.formatValue(value) + '"' : "—";
    }

    private static NameAndTypePanel dialogPanel(final Schema schema) {
        final NameAndTypePanel panel = new NameAndTypePanel(schema);
        panel.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        Help.install(panel, Help.Topic.ADDING);
        return panel;
    }

    /**
     * Enters name and type of new evidence.
     *
     * @param parent the dialog is centered on it, e.g. beside the image
     */
    public static Confirmed<Evidence>
        showCreateDialog(final Component parent, final Schema schema, final Evidence initial) {
        return EditorDialog.showCreateDialog(parent, "Name and type: " + initial,
                dialogPanel(schema), initial);
    }

    /** Shows name and type as a form, only what the evidence has. */
    public static void showViewDialog(final Component parent, final Schema schema, final Evidence evidence) {
        EditorDialog.showViewDialog(parent, "Name and type: " + evidence, dialogPanel(schema), evidence);
    }

    /**
     * Lets the user correct name, image, type and values, and makes them
     * confirm every change: it was entered from the evidence when it was
     * added.
     *
     * @param stored the evidence as stored
     * @param shown what to show, e.g. an earlier correction
     * @return the corrected evidence, as stored if changed back; empty if
     *         cancelled
     */
    public static Confirmed<Evidence>
        showCorrectDialog(final Component parent, final Schema schema,
                          final Evidence stored, final Evidence shown) {
        Evidence current = shown;
        while(true) {
            final NameAndTypePanel panel = dialogPanel(schema);
            panel.set(current);
            final Confirmed<Evidence> edited = EditorDialog.showEditDialog(parent,
                    "Correct name and type: " + stored, panel);
            if(edited.isEmpty()) {
                return edited;
            }
            current = edited.get();
            final List<String> changes = changes(stored, current);
            if(changes.isEmpty()) {
                return new Confirmed<>(stored);
            }
            final Boolean confirmed = confirm(parent, stored, changes);
            if(confirmed == null) {
                return new Confirmed<>();
            } else if(confirmed) {
                return new Confirmed<>(current);
            }
        }
    }

    /** @return true to correct, false to go back, null to cancel */
    private static Boolean confirm(final Component parent, final Evidence stored,
                                   final List<String> changes) {
        final StringBuilder list = new StringBuilder();
        for(final String change : changes) {
            list.append("• ").append(change).append('\n');
        }
        final JTextArea taChanges = new JTextArea(list.toString().trim(),
                Math.min(10, changes.size()), 50);
        taChanges.setEditable(false);
        final JCheckBox cbChecked = new JCheckBox("I checked this against the evidence itself");
        final JButton btCorrect = new JButton("Correct");
        final JButton btBack = new JButton("Back");
        final JButton btCancel = new JButton("Cancel");
        btCorrect.setEnabled(false);
        cbChecked.addItemListener(e -> btCorrect.setEnabled(cbChecked.isSelected()));
        final Object[] message = {
            "Name and type were entered from " + stored + " when it was added,\n"
                + "everything deduced from it relies on them. Correct only mistakes:",
            new JScrollPane(taChanges),
            cbChecked
        };
        final JOptionPane pane = new JOptionPane(message, JOptionPane.WARNING_MESSAGE,
                JOptionPane.DEFAULT_OPTION, null, new Object[]{btCorrect, btBack, btCancel}, btBack);
        for(final JButton button : new JButton[]{btCorrect, btBack, btCancel}) {
            button.addActionListener(e -> pane.setValue(button));
        }
        final JDialog dialog = pane.createDialog(parent, "Correct name and type");
        dialog.setVisible(true);
        dialog.dispose();
        final Object answer = pane.getValue();
        return answer==btCorrect ? Boolean.TRUE
               : answer==btBack ? Boolean.FALSE
               : null;
    }
}
