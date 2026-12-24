package knowledge.evidence;

import betterswing.collections.ListModifications;
import betterswing.collections.lists.ArrayListModel;
import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import betterswing.localdate.NullableLocalDateField;
import betterswing.localdate.NullableLocalDateFormatter;
import betterswing.text.NullableTextField;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.HierarchyEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.text.ParseException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import knowledge.graph.GraphPreview;
import knowledge.ink.Ink;
import knowledge.ink.InkLayer;
import knowledge.ink.InkEditor;
import knowledge.schema.Type;
import knowledge.schema.Attribute;
import knowledge.schema.Primitive;
import knowledge.schema.Schema;



/**
 * Builds the local knowledge of one evidence: objects with their values and
 * references to each other. The schema's object types suggest types and
 * attributes, but objects may have any. The ink stating a text or date can
 * be marked on the image: ✒ opens the evidence panel's {@link InkEditor},
 * the evidence panel shows the ink.
 */
public class SnippetPanel extends JPanel implements EditorComponent<Snippet> {

    /** Edits the ink of a value on the image. */
    interface InkEditing {
        /**
         * @param what whose ink it is, e.g. "birth of #1 Person"
         * @param ink its ink so far, null if none
         * @param others the other values' ink
         * @param done gets the ink marked (null if none), unless cancelled
         */
        void edit(String what, Ink ink, List<Ink> others, Consumer<Ink> done);
    }

    private static final Object NONE = new Object() {
        @Override
        public String toString() {
            return "<null>";
        }
    };

    /** Value type of a new attribute: refers to objects of a type not listed. */
    private static final Object OTHER_TYPE = new Object() {
        @Override
        public String toString() {
            return "→ Other type…";
        }
    };



    /** What an attribute holds. */
    private enum Kind {
        TEXT("Text"), DATE("Date"), OBJECT("Object");

        private final String text;

        Kind(final String text) {
            this.text = text;
        }

        static Kind of(final Object value) {
            return value instanceof LocalDate ? DATE
                   : value instanceof Reference ? OBJECT
                   : TEXT;
        }

        static Kind of(final Attribute attribute) {
            return attribute.isReference() ? OBJECT
                   : attribute.getPrimitive()==Primitive.DATE ? DATE
                   : TEXT;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /** Mutable working copy of an instance. */
    private static final class Draft {
        /** id in the snippet that was set, -1 if new */
        final int originalId;
        int id;
        String typeName;
        final Map<String, Object> values = new LinkedHashMap<>();
        /** attributes the type hasn't got, shown also while they're empty */
        final Map<String, Kind> added = new LinkedHashMap<>();
        /** type of the objects an added attribute refers to */
        final Map<String, String> targets = new LinkedHashMap<>();
        /** the ink stating a value, kept while the value is being retyped */
        final Map<String, Ink> ink = new LinkedHashMap<>();

        Draft(final int originalId, final int id, final String typeName) {
            this.originalId = originalId;
            this.id = id;
            this.typeName = typeName;
        }

        Instance toInstance() {
            return new Instance(id, typeName, values, ink);
        }

        void put(final String attribute, final Object value) {
            if(value != null) {
                values.put(attribute, value);
            } else {
                values.remove(attribute);
            }
        }
    }

    /** Writes a form field into the shown draft. */
    private interface FieldEditor {
        /**
         * @param strict whether invalid input is an error, else it's
         *        ignored (while typing)
         */
        void commit(boolean strict) throws InvalidInputException;
    }



    private final Schema schema;
    private final ArrayListModel<Draft> drafts = new ArrayListModel<>();
    private final List<FieldEditor> editors = new ArrayList<>();
    private Snippet initial = Snippet.EMPTY;
    private Draft shown = null;
    /** attribute whose editor gets the focus when the form is shown next */
    private String focusAttribute = null;
    private int nextId = 1;
    private boolean editable = true;
    private boolean adjusting = false;

    /** the object of the selected ink: of the focused field, or the one edited */
    private Draft inkDraft = null;
    /** the attribute of the selected ink, null if none */
    private String inkAttribute = null;
    private Runnable inkListener = () -> { };
    /** null if there is no image to mark ink on */
    private InkEditing inkEditing = null;
    /** the ✒ buttons of the shown form, by attribute */
    private final Map<String, JButton> inkButtons = new LinkedHashMap<>();
    /** the value editors of the shown form, by attribute */
    private final Map<String, JComponent> fields = new LinkedHashMap<>();

    private final JList<Draft> lObjects = new JList<>(drafts);
    private final JButton btAdd = button("＋", "Add object");
    private final JButton btUp = button("˄", "Up");
    private final JButton btDown = button("˅", "Down");
    private final JButton btRemove = button("－", "Remove object");
    /** the buttons beside the objects, only when editable */
    private final JPanel pControls = new JPanel(new BorderLayout());
    private final JPanel pForm = new JPanel(new GridBagLayout());
    private final GraphPreview pPreview = new GraphPreview();



    public SnippetPanel(final Schema schema) throws NullPointerException {
        super(new BorderLayout(0, 6));
        this.schema = Objects.requireNonNull(schema);

        //objects
        lObjects.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lObjects.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list,
                    final Object value, final int index,
                    final boolean isSelected, final boolean cellHasFocus) {
                return super.getListCellRendererComponent(list,
                        describe((Draft)value), index, isSelected, cellHasFocus);
            }
        });
        lObjects.addListSelectionListener(e -> {
            if(!e.getValueIsAdjusting()) {
                onSelection();
            }
        });
        lObjects.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "remove");
        lObjects.getActionMap().put("remove", new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                if(editable) {
                    onRemove();
                }
            }
        });
        final JPanel pButtons = new JPanel(new GridLayout(0, 1));
        pButtons.add(btAdd);
        pButtons.add(btUp);
        pButtons.add(btDown);
        pButtons.add(btRemove);
        pControls.add(pButtons, BorderLayout.NORTH);
        final JPanel pObjects = new JPanel(new BorderLayout());
        pObjects.add(new JScrollPane(lObjects), BorderLayout.CENTER);
        pObjects.add(pControls, BorderLayout.EAST);
        pObjects.setBorder(BorderFactory.createTitledBorder("Objects deduced from this evidence"));
        btAdd.addActionListener(e -> onAdd());
        btUp.addActionListener(e -> onMove(true));
        btDown.addActionListener(e -> onMove(false));
        btRemove.addActionListener(e -> onRemove());

        //form
        final JScrollPane spForm = new JScrollPane(pForm);
        spForm.setBorder(BorderFactory.createTitledBorder("Selected object"));
        spForm.getVerticalScrollBar().setUnitIncrement(16);

        final JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, pObjects, spForm);
        split.setResizeWeight(0.4);
        split.setBorder(null);

        //what it states, click a box to select its object
        pPreview.setSelectionListener(this::setSelectedId);
        pPreview.setBorder(BorderFactory.createEtchedBorder());

        final JSplitPane outer = new JSplitPane(JSplitPane.VERTICAL_SPLIT, split, pPreview);
        outer.setResizeWeight(0.7);
        outer.setBorder(null);
        add(outer, BorderLayout.CENTER);

        showForm(null);
    }



    private static JButton button(final String text, final String toolTip) {
        final JButton button = new JButton(text);
        button.setToolTipText(toolTip);
        return button;
    }

    private static JButton smallButton(final String text, final String toolTip) {
        final JButton button = button(text, toolTip);
        button.setMargin(new Insets(1, 4, 1, 4));
        return button;
    }

    private String describe(final Draft draft) {
        final StringJoiner incoming = new StringJoiner(", ");
        for(final Draft other : drafts) {
            for(final Map.Entry<String, Object> entry : other.values.entrySet()) {
                if(entry.getValue() instanceof Reference
                        && ((Reference)entry.getValue()).getTarget() == draft.id) {
                    incoming.add("#" + other.id + "." + entry.getKey());
                }
            }
        }
        final String summary = Describer.summary(schema, draft.toInstance());
        return incoming.length()==0 ? summary : summary + "   ← " + incoming;
    }

    private Draft draft(final int id) {
        for(final Draft draft : drafts) {
            if(draft.id == id) {
                return draft;
            }
        }
        return null;
    }

    /** @return the object type of the draft, null if the schema hasn't got it */
    private Type objectType(final Draft draft) {
        return schema.getObjectType(draft.typeName);
    }

    /** @return the object type's attributes, then the others of the draft */
    private List<String> attributes(final Draft draft) {
        final List<String> result = new ArrayList<>();
        final Type objectType = objectType(draft);
        if(objectType != null) {
            for(final Attribute defined : objectType.getAttributes()) {
                result.add(defined.getName());
            }
        }
        for(final String attribute : draft.values.keySet()) {
            if(!result.contains(attribute)) {
                result.add(attribute);
            }
        }
        for(final String attribute : draft.added.keySet()) {
            if(!result.contains(attribute)) {
                result.add(attribute);
            }
        }
        return result;
    }

    /** @return the object type's attribute of that name, null if there is none */
    private Attribute typeAttribute(final Draft draft, final String attribute) {
        final Type objectType = objectType(draft);
        return objectType!=null ? objectType.getAttribute(attribute) : null;
    }

    /** @return what the attribute holds: its value's kind, else as declared */
    private Kind kind(final Draft draft, final String attribute) {
        final Object value = draft.values.get(attribute);
        if(value != null) {
            return Kind.of(value);
        }
        if(draft.added.containsKey(attribute)) {
            return draft.added.get(attribute);
        }
        final Attribute defined = typeAttribute(draft, attribute);
        return defined!=null ? Kind.of(defined) : Kind.TEXT;
    }

    /**
     * @return the type of the objects the attribute refers to: as its
     *         object type says, as chosen when it was added, else the type of
     *         the object it refers to; null if unknown
     */
    private String targetType(final Draft draft, final String attribute) {
        final Attribute defined = typeAttribute(draft, attribute);
        if(defined!=null && defined.isReference()) {
            return defined.getValueType();
        }
        final String chosen = draft.targets.get(attribute);
        if(chosen != null) {
            return chosen;
        }
        final Object value = draft.values.get(attribute);
        final Draft target = value instanceof Reference ? draft(((Reference)value).getTarget()) : null;
        return target!=null ? target.typeName : null;
    }

    /** @return the object types, then the other types of this evidence */
    private List<String> typeNames() {
        final List<String> names = new ArrayList<>();
        for(final Type objectType : schema.getObjectTypes()) {
            names.add(objectType.getName());
        }
        for(final Draft draft : drafts) {
            if(!names.contains(draft.typeName)) {
                names.add(draft.typeName);
            }
        }
        return names;
    }

    /**
     * Asks for a name until it's valid.
     *
     * @return the name, null if cancelled
     */
    private String askName(final String title, final String message, final String initial) {
        String text = initial;
        while(true) {
            final Object answer = JOptionPane.showInputDialog(this, message, title,
                    JOptionPane.QUESTION_MESSAGE, null, null, text);
            if(answer == null) {
                return null;
            }
            text = answer.toString().trim();
            if(Schema.isTypeName(text)) {
                return text;
            }
            JOptionPane.showMessageDialog(this, Schema.NAME_RULE, title, JOptionPane.WARNING_MESSAGE);
        }
    }

    /**
     * Lets the user pick a type from a menu below the component: an object
     * type, one of this evidence or any other.
     *
     * @param title of the dialog asking for another type, e.g. "New object"
     */
    private void chooseType(final JComponent anchor, final String title, final Consumer<String> chosen) {
        final JPopupMenu menu = new JPopupMenu();
        final List<String> names = typeNames();
        for(int i=0; i<names.size(); ++i) {
            if(i>0 && i==schema.getObjectTypes().size()) {
                menu.addSeparator(); //types the schema hasn't got
            }
            final String name = names.get(i);
            final Type objectType = schema.getObjectType(name);
            final JMenuItem item = new JMenuItem(name);
            item.setToolTipText(objectType!=null ? objectType.describe()
                    : "Used in this evidence, the schema hasn't got it");
            item.addActionListener(e -> chosen.accept(name));
            menu.add(item);
        }
        if(!names.isEmpty()) {
            menu.addSeparator();
        }
        final JMenuItem other = new JMenuItem("Other type…");
        other.setToolTipText("An object of a type the schema hasn't got");
        other.addActionListener(e -> {
            final String name = askName(title, "Type:", "");
            if(name != null) {
                chosen.accept(name);
            }
        });
        menu.add(other);
        menu.show(anchor, 0, anchor.getHeight());
    }

    private Snippet current() {
        final List<Instance> instances = new ArrayList<>();
        for(final Draft draft : drafts) {
            instances.add(draft.toInstance());
        }
        return new Snippet(instances);
    }

    /** Shows what the objects state now in the graph. */
    private void updatePreview() {
        pPreview.setSnippet(schema, current());
        pPreview.setSelectedInstance(getSelectedId());
    }

    private void updateButtons() {
        final boolean selected = lObjects.getSelectedIndex() >= 0;
        pControls.setVisible(editable);
        btUp.setEnabled(selected);
        btDown.setEnabled(selected);
        btRemove.setEnabled(selected);
    }

    private void showError(final InvalidInputException ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(),
                "Invalid input", JOptionPane.ERROR_MESSAGE);
        ex.getComponent().requestFocusInWindow();
    }



    private void commitForm(final boolean strict) throws InvalidInputException {
        for(final FieldEditor editor : editors) {
            editor.commit(strict);
        }
    }

    /** While typing: invalid input is ignored for now. */
    private void commitLive() {
        try {
            commitForm(false);
        } catch(final InvalidInputException ex) {
            //not while typing
        }
        lObjects.repaint();
        updatePreview();
    }

    /** @return whether the shown form is valid and was committed */
    private boolean commitShown() {
        try {
            commitForm(true);
            return true;
        } catch(final InvalidInputException ex) {
            showError(ex);
            return false;
        }
    }

    private void select(final Draft draft) {
        lObjects.setSelectedValue(draft, true);
    }

    private void onSelection() {
        updateButtons();
        if(adjusting) {
            return;
        }
        final Draft selected = lObjects.getSelectedValue();
        if(selected == shown) {
            return;
        }
        try {
            commitForm(true);
        } catch(final InvalidInputException ex) {
            adjusting = true;
            try {
                select(shown);
            } finally {
                adjusting = false;
            }
            pPreview.setSelectedInstance(getSelectedId());
            showError(ex);
            return;
        }
        showForm(selected);
        updatePreview();
    }

    private void createAndSelect(final String typeName,
                                 final Draft owner, final String attribute) {
        if(!commitShown()) {
            return;
        }
        final Draft draft = new Draft(-1, nextId++, typeName);
        drafts.add(draft);
        if(owner != null) {
            owner.put(attribute, new Reference(draft.id));
        }
        renumber();
        select(draft);
        updatePreview();
    }

    private void onAdd() {
        chooseType(btAdd, "New object", name -> createAndSelect(name, null, null));
    }

    /** Attributes the type hasn't got stay in the form when they're emptied, like added ones. */
    private void keepOthers(final Draft draft, final String typeName) {
        final Type type = schema.getObjectType(typeName);
        final Set<String> attributes = new LinkedHashSet<>(draft.values.keySet());
        attributes.addAll(draft.ink.keySet());
        for(final String attribute : attributes) {
            if(type==null || type.getAttribute(attribute)==null) {
                draft.added.putIfAbsent(attribute, kind(draft, attribute));
            }
        }
    }

    /** The values stay, those not in the new object type as extra attributes. */
    private void onChangeType(final Draft draft, final JComponent anchor) {
        if(!commitShown()) {
            return;
        }
        chooseType(anchor, "Change type of #" + draft.id, name -> {
            if(!name.equals(draft.typeName)) {
                keepOthers(draft, name);
                draft.typeName = name;
                showForm(draft);
                lObjects.repaint();
                updatePreview();
            }
        });
    }

    private void onAddAttribute(final Draft draft) {
        if(!commitShown()) {
            return;
        }
        final JTextField tfName = new JTextField(18);
        final DefaultComboBoxModel<Object> types = new DefaultComboBoxModel<>();
        types.addElement(Kind.TEXT);
        types.addElement(Kind.DATE);
        for(final String typeName : typeNames()) {
            types.addElement(typeName);
        }
        types.addElement(OTHER_TYPE);
        final JComboBox<Object> cbKind = new JComboBox<>(types);
        cbKind.setMaximumRowCount(16);
        cbKind.setToolTipText("Text, date or a reference to another object of this evidence, of a type");
        cbKind.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value,
                    final int index, final boolean selected, final boolean focused) {
                return super.getListCellRendererComponent(list,
                        value instanceof String ? "→ " + value : String.valueOf(value),
                        index, selected, focused);
            }
        });
        final JPanel panel = new JPanel(new GridBagLayout());
        final GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 2, 2, 6);
        c.anchor = GridBagConstraints.LINE_START;
        panel.add(new JLabel("Name"), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(tfName, c);
        c.gridx = 0;
        c.gridy = 1;
        c.fill = GridBagConstraints.NONE;
        panel.add(new JLabel("Value"), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(cbKind, c);
        tfName.addHierarchyListener(e -> { //JOptionPane focuses its buttons
            if((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED)!=0 && tfName.isShowing()) {
                SwingUtilities.invokeLater(tfName::requestFocusInWindow);
            }
        });

        final String title = "Add attribute to #" + draft.id + " " + draft.typeName;
        String name;
        Object type;
        while(true) {
            if(JOptionPane.showConfirmDialog(this, panel, title, JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
                return;
            }
            name = tfName.getText().trim();
            type = cbKind.getSelectedItem();
            final String problem = !Schema.isAttributeName(name) ? Schema.NAME_RULE
                    : attributes(draft).contains(name)
                      ? "#" + draft.id + " already has an attribute " + name + "."
                      : null;
            if(problem != null) {
                JOptionPane.showMessageDialog(this, problem, title, JOptionPane.WARNING_MESSAGE);
                continue;
            }
            if(type == OTHER_TYPE) {
                type = askName(title, "Type of the objects " + name + " refers to:", "");
                if(type == null) {
                    continue;
                }
            }
            break;
        }
        if(type instanceof Kind) {
            draft.added.put(name, (Kind)type);
        } else {
            draft.added.put(name, Kind.OBJECT);
            draft.targets.put(name, (String)type);
        }
        focusAttribute = name;
        showForm(draft);
    }

    private void onRemoveAttribute(final Draft draft, final String attribute) {
        if(!commitShown()) {
            return;
        }
        draft.values.remove(attribute);
        draft.added.remove(attribute);
        draft.targets.remove(attribute);
        draft.ink.remove(attribute);
        if(draft==inkDraft && attribute.equals(inkAttribute)) {
            inkAttribute = null;
        }
        showForm(draft);
        lObjects.repaint();
        updatePreview();
    }

    private void onMove(final boolean up) {
        final int[] indices = lObjects.getSelectedIndices();
        if(indices.length==0 || !commitShown()) {
            return;
        }
        adjusting = true;
        try {
            if(up) {
                ListModifications.moveDown(drafts, indices);
            } else {
                ListModifications.moveUp(drafts, indices);
            }
            lObjects.setSelectedIndices(indices);
        } finally {
            adjusting = false;
        }
        renumber();
        updatePreview();
    }

    private void onRemove() {
        final int index = lObjects.getSelectedIndex();
        if(index < 0) {
            return;
        }
        final Draft removed = drafts.get(index);
        for(final Draft other : drafts) {
            other.values.entrySet().removeIf(entry ->
                    entry.getValue() instanceof Reference
                    && ((Reference)entry.getValue()).getTarget() == removed.id);
        }
        adjusting = true;
        try {
            drafts.remove(index);
            editors.clear();
            shown = null;
        } finally {
            adjusting = false;
        }
        renumber();
        if(drafts.isEmpty()) {
            showForm(null);
        } else {
            lObjects.setSelectedIndex(Math.min(index, drafts.size()-1));
        }
        updateButtons();
        updatePreview();
    }

    /**
     * Numbers the objects #1, #2, … in list order after the list changed,
     * references follow. Loaded objects keep their numbers until then.
     */
    private void renumber() {
        final List<Instance> renumbered = current().renumbered().getInstances();
        boolean changed = false;
        for(int i=0; i<drafts.size(); ++i) {
            final Draft draft = drafts.get(i);
            changed |= draft.id != renumbered.get(i).getId();
            draft.id = renumbered.get(i).getId();
            draft.values.clear();
            renumbered.get(i).getValues().forEach(draft::put);
        }
        nextId = drafts.size() + 1;
        if(changed) {
            if(shown != null) {
                showForm(shown); //title and reference choices show the numbers
            }
            lObjects.repaint();
        }
    }



    private void showForm(final Draft draft) {
        if(draft != inkDraft) { //the ink of another object's field
            inkDraft = null;
            inkAttribute = null;
        }
        shown = draft;
        editors.clear();
        inkButtons.clear();
        fields.clear();
        pForm.removeAll();

        final GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.insets = new Insets(3, 6, 3, 6);
        c.anchor = GridBagConstraints.LINE_START;
        if(draft != null) {
            final Type objectType = objectType(draft);
            final JLabel lTitle = new JLabel("#" + draft.id + " " + draft.typeName);
            lTitle.setFont(lTitle.getFont().deriveFont(Font.BOLD, lTitle.getFont().getSize2D() + 2));
            lTitle.setToolTipText(objectType!=null ? objectType.describe()
                    : "The schema hasn't got " + draft.typeName);
            final JPanel pTitle = new JPanel(new BorderLayout(6, 0));
            pTitle.add(lTitle, BorderLayout.CENTER);
            if(editable) {
                final JButton btType = smallButton("✎", "Change the type of this object");
                btType.addActionListener(e -> onChangeType(draft, btType));
                pTitle.add(btType, BorderLayout.EAST);
            }
            c.gridwidth = 4;
            pForm.add(pTitle, c);
            c.gridwidth = 1;

            JComponent focus = null;
            boolean inType = false, separated = false;
            for(final String attribute : attributes(draft)) {
                if(!editable && draft.values.get(attribute)==null) {
                    continue; //a summary: what the evidence states
                }
                final Attribute defined = typeAttribute(draft, attribute);
                inType |= defined != null;
                if(defined==null && inType && !separated) { //the others below a line
                    separated = true;
                    ++c.gridy;
                    c.gridx = 0;
                    c.gridwidth = 4;
                    c.fill = GridBagConstraints.HORIZONTAL;
                    pForm.add(new JSeparator(), c);
                    c.gridwidth = 1;
                }
                final Kind kind = kind(draft, attribute);
                ++c.gridy;
                c.gridx = 0;
                c.weightx = 0;
                c.fill = GridBagConstraints.NONE;
                final String target = kind==Kind.OBJECT ? targetType(draft, attribute) : null;
                final JLabel label = new JLabel(attribute);
                label.setToolTipText(defined!=null ? defined.describe() + ", from the type"
                        : (target!=null ? "→ " + target : kind) + ", not in the type");
                pForm.add(label, c);
                c.gridx = 1;
                c.weightx = 1;
                c.fill = GridBagConstraints.HORIZONTAL;
                final JComponent editor = createEditor(draft, attribute, kind, target);
                pForm.add(editor, c);
                fields.put(attribute, editor instanceof JPanel ? (JComponent)editor.getComponent(0) : editor);
                if(attribute.equals(focusAttribute)) {
                    focus = fields.get(attribute);
                }
                if(editable && kind!=Kind.OBJECT) {
                    c.gridx = 2;
                    c.weightx = 0;
                    c.fill = GridBagConstraints.NONE;
                    final JButton btInk = new JButton("✒");
                    btInk.setMargin(new Insets(1, 4, 1, 4));
                    btInk.setFocusable(false); //the focus stays where the value is typed
                    btInk.addActionListener(e -> onEditInk(draft, attribute));
                    inkButtons.put(attribute, btInk);
                    pForm.add(btInk, c);
                }
                if(defined==null && editable) {
                    c.gridx = 3;
                    c.weightx = 0;
                    c.fill = GridBagConstraints.NONE;
                    final JButton btRemoveAttribute = smallButton("－", "Remove the attribute " + attribute);
                    btRemoveAttribute.addActionListener(e -> onRemoveAttribute(draft, attribute));
                    pForm.add(btRemoveAttribute, c);
                }
            }
            focusAttribute = null;

            ++c.gridy;
            c.gridx = 0;
            c.gridwidth = 4;
            c.weightx = 0;
            c.fill = GridBagConstraints.NONE;
            if(editable) {
                final JButton btAttribute = smallButton("＋ Attribute…",
                        "Add an attribute the type hasn't got");
                btAttribute.addActionListener(e -> onAddAttribute(draft));
                pForm.add(btAttribute, c);
                ++c.gridy;
            }
            c.weighty = 1;
            pForm.add(Box.createGlue(), c);
            if(focus != null) {
                SwingUtilities.invokeLater(focus::requestFocusInWindow);
            }
        }
        pForm.revalidate();
        pForm.repaint();
        inkChanged();
    }

    private DocumentListener liveListener() {
        return new DocumentListener() {
            @Override
            public void insertUpdate(final DocumentEvent e) {
                SwingUtilities.invokeLater(SnippetPanel.this::commitLive);
            }
            @Override
            public void removeUpdate(final DocumentEvent e) {
                SwingUtilities.invokeLater(SnippetPanel.this::commitLive);
            }
            @Override
            public void changedUpdate(final DocumentEvent e) { }
        };
    }

    /**
     * @param targetType type of the objects a reference refers to, null
     *        if unknown
     */
    private JComponent createEditor(final Draft draft, final String name,
                                    final Kind kind, final String targetType) {
        final Object value = draft.values.get(name);
        switch(kind) {
            case OBJECT:
                return createReferenceEditor(draft, name, targetType);
            case DATE: {
                final NullableLocalDateField df = new NullableLocalDateField((LocalDate)value);
                df.setToolTipText("dd.MM.yyyy, empty if unknown");
                df.setEditable(editable);
                df.addFocusListener(inkFocus(draft, name));
                df.getDocument().addDocumentListener(liveListener());
                final NullableLocalDateFormatter quiet = new NullableLocalDateFormatter();
                editors.add(strict -> {
                    if(strict) {
                        try {
                            draft.put(name, df.get());
                        } catch(final InvalidInputException ex) {
                            throw new InvalidInputException("Invalid date for "
                                    + name + ", use dd.MM.yyyy", df, ex);
                        }
                    } else {
                        try { //don't touch the field while typing
                            draft.put(name, quiet.stringToValue(df.getText()));
                        } catch(final ParseException ex) {
                            //incomplete
                        }
                    }
                });
                return df;
            }
            case TEXT:
            default: {
                final NullableTextField tf = new NullableTextField((String)value, 20);
                tf.setEditable(editable);
                tf.addFocusListener(inkFocus(draft, name));
                tf.getDocument().addDocumentListener(liveListener());
                tf.addKeyListener(new KeyAdapter() { //null toggles aren't edits
                    @Override
                    public void keyReleased(final KeyEvent e) {
                        commitLive();
                    }
                });
                editors.add(strict -> draft.put(name, tf.get()));
                return tf;
            }
        }
    }

    /**
     * The other objects of the type can be chosen, and the one referred to.
     *
     * @param targetType type of the objects, null if unknown: any then
     */
    private JComponent createReferenceEditor(final Draft draft, final String name,
                                             final String targetType) {
        if(!editable) { //the object referred to, to go to it
            final Object value = draft.values.get(name);
            final Draft target = value instanceof Reference ? draft(((Reference)value).getTarget()) : null;
            final JTextField tf = new JTextField(target!=null
                    ? Describer.summary(schema, target.toInstance()) : String.valueOf(value));
            tf.setEditable(false);
            tf.addFocusListener(inkFocus(draft, name));
            final JButton btGo = smallButton("→", "Go to the referenced object");
            btGo.setEnabled(target != null);
            btGo.addActionListener(e -> select(target));
            final JPanel panel = new JPanel(new BorderLayout(4, 0));
            panel.add(tf, BorderLayout.CENTER);
            panel.add(btGo, BorderLayout.EAST);
            return panel;
        }
        if(targetType != null) { //stays when the reference is cleared
            draft.targets.putIfAbsent(name, targetType);
        }
        final DefaultComboBoxModel<Object> model = new DefaultComboBoxModel<>();
        model.addElement(NONE);
        Object selected = NONE;
        final Object value = draft.values.get(name);
        for(final Draft other : drafts) {
            final boolean referred = value instanceof Reference
                    && ((Reference)value).getTarget() == other.id;
            if(other!=draft && (targetType==null || other.typeName.equals(targetType)) || referred) {
                model.addElement(other);
            }
            if(referred) {
                selected = other;
            }
        }
        model.setSelectedItem(selected);

        final JComboBox<Object> combo = new JComboBox<>(model);
        combo.addFocusListener(inkFocus(draft, name));
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list,
                    final Object value, final int index,
                    final boolean isSelected, final boolean cellHasFocus) {
                return super.getListCellRendererComponent(list,
                        value instanceof Draft
                        ? Describer.summary(schema, ((Draft)value).toInstance())
                        : String.valueOf(value),
                        index, isSelected, cellHasFocus);
            }
        });
        final JButton btNew = smallButton("＋", "New " + (targetType!=null ? targetType : "object")
                + " as " + name);
        btNew.addActionListener(e -> {
            if(targetType != null) {
                createAndSelect(targetType, draft, name);
            } else {
                chooseType(btNew, "New object", typeName -> createAndSelect(typeName, draft, name));
            }
        });
        final JButton btGo = smallButton("→", "Go to the referenced object");
        btGo.setEnabled(selected != NONE);
        btGo.addActionListener(e -> {
            if(combo.getSelectedItem() instanceof Draft) {
                select((Draft)combo.getSelectedItem());
            }
        });
        combo.addActionListener(e -> {
            final Object item = combo.getSelectedItem();
            draft.put(name, item instanceof Draft ? new Reference(((Draft)item).id) : null);
            if(targetType==null && item instanceof Draft) {
                draft.targets.put(name, ((Draft)item).typeName);
            }
            btGo.setEnabled(item instanceof Draft);
            lObjects.repaint();
            updatePreview();
        });

        final JPanel pButtons = new JPanel(new GridLayout(1, 0, 2, 0));
        pButtons.add(btNew);
        pButtons.add(btGo);
        final JPanel panel = new JPanel(new BorderLayout(4, 0));
        panel.add(combo, BorderLayout.CENTER);
        panel.add(pButtons, BorderLayout.EAST);
        return panel;
    }



    @Override
    public void setEditable(final boolean editable) {
        commitLive();
        this.editable = editable;
        updateButtons();
        showForm(shown);
    }

    @Override
    public boolean isDirty() {
        try {
            return !get().equals(initial);
        } catch(final InvalidInputException ex) {
            return true;
        }
    }

    @Override
    public Snippet get() throws InvalidInputException {
        commitForm(true);
        for(final Draft draft : drafts) {
            for(final String attribute : draft.ink.keySet()) {
                if(!draft.values.containsKey(attribute)) {
                    throw new InvalidInputException("The ink of " + attribute + " of #" + draft.id + " "
                            + draft.typeName + " is marked, but it has no value:"
                            + " enter it, or erase its ink with ✒.", lObjects, null);
                }
            }
        }
        return current();
    }

    @Override
    public void set(final Snippet snippet) {
        initial = snippet!=null ? snippet : Snippet.EMPTY;
        adjusting = true;
        try {
            drafts.clear();
            editors.clear();
            shown = null;
            nextId = 1;
            for(final Instance instance : initial.getInstances()) {
                final Draft draft = new Draft(instance.getId(), instance.getId(),
                        instance.getType());
                draft.values.putAll(instance.getValues());
                draft.ink.putAll(instance.getInk());
                keepOthers(draft, draft.typeName);
                drafts.add(draft);
                nextId = Math.max(nextId, instance.getId() + 1);
            }
        } finally {
            adjusting = false;
        }
        if(drafts.isEmpty()) {
            showForm(null);
        } else {
            lObjects.setSelectedIndex(0);
        }
        updateButtons();
        updatePreview();
    }

    private FocusListener inkFocus(final Draft draft, final String attribute) {
        return new FocusAdapter() {
            @Override
            public void focusGained(final FocusEvent e) {
                if(draft == shown) {
                    selectInk(draft, attribute);
                }
            }
        };
    }

    /** The field got the focus: its ink is selected. */
    private void selectInk(final Draft draft, final String attribute) {
        if(draft==inkDraft && attribute.equals(inkAttribute)) {
            return;
        }
        inkDraft = draft;
        inkAttribute = attribute;
        inkChanged();
    }

    /** ✒: edits the value's ink. */
    private void onEditInk(final Draft draft, final String attribute) {
        if(inkEditing == null) {
            return;
        }
        selectInk(draft, attribute);
        final List<Ink> others = getAllInk();
        others.remove(draft.ink.get(attribute));
        inkEditing.edit(attribute + " of #" + draft.id + " " + draft.typeName, draft.ink.get(attribute), others,
                ink -> {
                    if(ink != null) {
                        draft.ink.put(attribute, ink);
                    } else {
                        draft.ink.remove(attribute);
                    }
                    inkChanged();
                });
        //back in this window, the value's field has the focus and its ink stays selected
        final JComponent field = fields.get(attribute);
        if(field!=null && draft==shown) {
            field.requestFocusInWindow();
        }
    }

    private void inkChanged() {
        for(final Map.Entry<String, JButton> entry : inkButtons.entrySet()) {
            final String attribute = entry.getKey();
            final JButton button = entry.getValue();
            final boolean marked = shown!=null && shown.ink.containsKey(attribute);
            button.setEnabled(inkEditing != null);
            button.setForeground(marked ? InkLayer.COLOR : null);
            button.setToolTipText(inkEditing == null ? "Ink can only be marked on an image"
                    : "Mark the ink of " + attribute + " on the image" + (marked ? " (marked: blue)" : ""));
        }
        inkListener.run();
    }

    /** @param listener told when ink or the selected ink changes */
    void setInkListener(final Runnable listener) {
        inkListener = Objects.requireNonNull(listener);
    }

    /** @return all ink marked, also of values being retyped */
    List<Ink> getAllInk() {
        final List<Ink> all = new ArrayList<>();
        for(final Draft draft : drafts) {
            all.addAll(draft.ink.values());
        }
        return all;
    }

    /** @param editing edits ink on the image, null if there is no image */
    void setInkEditing(final InkEditing editing) {
        inkEditing = editing;
        inkChanged();
    }

    /** @return the ink of the focused value or the one edited last, null if none */
    Ink getSelectedInk() {
        return inkDraft!=null && inkAttribute!=null ? inkDraft.ink.get(inkAttribute) : null;
    }

    /**
     * Goes to the value whose ink is at the pixel of the image.
     *
     * @return whether there is ink
     */
    boolean selectInkAt(final int x, final int y) {
        for(final Draft draft : drafts) {
            for(final Map.Entry<String, Ink> entry : draft.ink.entrySet()) {
                if(entry.getValue().contains(x, y)) {
                    if(draft != shown) {
                        select(draft);
                    }
                    if(draft == shown) { //else the form before is invalid
                        selectInk(draft, entry.getKey());
                        final JComponent field = fields.get(entry.getKey());
                        if(field != null) {
                            field.requestFocusInWindow();
                        }
                    }
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * @return id in the set snippet to id now, for the objects not removed
     */
    Map<Integer, Integer> getIdMapping() {
        final Map<Integer, Integer> mapping = new LinkedHashMap<>();
        for(final Draft draft : drafts) {
            if(draft.originalId >= 0) {
                mapping.put(draft.originalId, draft.id);
            }
        }
        return mapping;
    }

    /** @return the id of the selected object, -1 if none is */
    int getSelectedId() {
        final Draft draft = lObjects.getSelectedValue();
        return draft!=null ? draft.id : -1;
    }

    void setSelectedId(final int id) {
        final Draft draft = draft(id);
        if(draft != null) {
            select(draft);
        }
    }
}
