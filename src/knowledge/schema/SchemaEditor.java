package knowledge.schema;

import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import knowledge.Help;
import knowledge.evidence.Evidence;
import static knowledge.evidence.Describer.escape;



/**
 * Edits the schema with components: the object types and the evidence types,
 * each a list of types with the attributes of the selected one.
 * <p>
 * Each type and attribute remembers the name it had: renaming it renames it
 * in what has it too, in the objects of all evidence or in the evidence.
 * <p>
 * The types can be exported to a file and replaced by those of one.
 */
public class SchemaEditor extends JPanel implements EditorComponent<SchemaChange> {

    private static final String MUTED = "#777777";



    /** An attribute being edited. */
    static final class AttributeDraft {
        /** the name that objects or evidence have, null if new */
        final String original;
        String name;
        /** a {@link Primitive} or a {@link TypeDraft} */
        Object valueType;
        boolean required;

        AttributeDraft(final String original, final String name, final Object valueType, final boolean required) {
            this.original = original;
            this.name = name;
            this.valueType = valueType;
            this.required = required;
        }

        /** @return as written in the schema */
        String valueTypeName() {
            return valueType instanceof TypeDraft ? ((TypeDraft)valueType).name : valueType.toString();
        }
    }

    /** A type being edited. */
    static final class TypeDraft {
        /** the name that objects or evidence have, null if new */
        final String original;
        String name;
        final List<AttributeDraft> attributes = new ArrayList<>();

        TypeDraft(final String original, final String name) {
            this.original = original;
            this.name = name;
        }

        /** @return the attribute that has or had the name, null if none */
        AttributeDraft attribute(final String name) {
            for(final AttributeDraft attribute : attributes) {
                if(name.equals(attribute.original)) {
                    return attribute;
                }
            }
            for(final AttributeDraft attribute : attributes) {
                if(name.equals(attribute.name)) {
                    return attribute;
                }
            }
            return null;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /** What "Add what objects use" would add to the object types, to confirm first. */
    static final class Addition {
        /** names of the new types */
        final List<String> types = new ArrayList<>();
        /**
         * a {@link TypeDraft} or the name of a new type, to the attributes to
         * add with their {@link Primitive}, {@link TypeDraft} or name of a new
         * type
         */
        final Map<Object, Map<String, Object>> attributes = new LinkedHashMap<>();
        /** what objects use that can't be added, with why */
        final List<String> skipped = new ArrayList<>();

        boolean isEmpty() {
            return types.isEmpty() && attributes.isEmpty();
        }

        /** @return like {@link Attribute#describe}, e.g. "birth → Event" */
        private static String describe(final String attribute, final Object valueType) {
            return valueType==Primitive.TEXT ? attribute
                   : valueType==Primitive.DATE ? attribute + " (date)"
                   : attribute + " → " + valueType;
        }

        private String listed(final Object owner) {
            final List<String> list = new ArrayList<>();
            attributes.getOrDefault(owner, Collections.emptyMap())
                    .forEach((attribute, valueType) -> list.add(describe(attribute, valueType)));
            return String.join(", ", list);
        }

        /** @return the changes, e.g. "New types:\n• Occupation: title" */
        String describe() {
            final StringBuilder text = new StringBuilder();
            if(!types.isEmpty()) {
                text.append("New types:");
                for(final String typeName : types) {
                    text.append("\n• ").append(typeName).append(": ").append(listed(typeName));
                }
            }
            final List<String> changed = new ArrayList<>();
            for(final Object owner : attributes.keySet()) {
                if(owner instanceof TypeDraft) {
                    changed.add("\n• " + owner + ": " + listed(owner));
                }
            }
            if(!changed.isEmpty()) {
                text.append(text.length()>0 ? "\n\n" : "").append("New attributes:");
                changed.forEach(text::append);
            }
            if(!skipped.isEmpty()) {
                text.append(text.length()>0 ? "\n\n" : "").append("Left out:\n• ")
                        .append(String.join("\n• ", skipped));
            }
            return text.toString();
        }
    }



    /** The types of one kind with the form of the selected one. */
    private final class TypesPanel extends JPanel {

        final boolean evidenceTypes;
        final String things; //"objects" or "evidence"
        /** what the objects or the evidence have */
        final Usage usage;
        final DefaultListModel<TypeDraft> types = new DefaultListModel<>();
        final JList<TypeDraft> lTypes = new JList<>(types);
        final JButton btAdd = small("＋", "New type");
        final JButton btRemove = small("－", "Remove the type");
        final JButton btUp = small("˄", "Up");
        final JButton btDown = small("˅", "Down");
        final JPanel pForm = new JPanel(new GridBagLayout());
        /** name fields of the shown form, to point at invalid names */
        final Map<Object, JTextField> nameFields = new LinkedHashMap<>();
        TypeDraft shown = null;
        boolean adjusting = false;

        TypesPanel(final boolean evidenceTypes, final Usage usage, final JComponent below) {
            super(new BorderLayout(0, 6));
            this.evidenceTypes = evidenceTypes;
            this.things = evidenceTypes ? "evidence" : "objects";
            this.usage = usage;
            setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

            lTypes.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            lTypes.setCellRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(final JList<?> list, final Object value,
                        final int index, final boolean selected, final boolean focused) {
                    final TypeDraft draft = (TypeDraft)value;
                    //light colors only on the dark selection of a focused list
                    final boolean inverse = selected && list.isFocusOwner();
                    super.getListCellRendererComponent(list, "<html>" + escape(draft.name)
                            + " <font color=\"" + (inverse ? "#dddddd" : MUTED) + "\">" + usedBy(draft)
                            + "</font></html>", index, selected, focused);
                    if(selected && !inverse) {
                        setForeground(list.getForeground());
                    }
                    return this;
                }
            });
            lTypes.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(final FocusEvent e) {
                    lTypes.repaint();
                }
                @Override
                public void focusLost(final FocusEvent e) {
                    lTypes.repaint();
                }
            });
            lTypes.addListSelectionListener(e -> {
                if(!e.getValueIsAdjusting() && !adjusting) {
                    showForm(lTypes.getSelectedValue());
                }
            });
            btAdd.addActionListener(e -> onAddType());
            btRemove.addActionListener(e -> onRemoveType());
            btUp.addActionListener(e -> onMoveType(-1));
            btDown.addActionListener(e -> onMoveType(1));
            final JPanel pButtons = new JPanel(new GridLayout(1, 0, 2, 0));
            pButtons.add(btAdd);
            pButtons.add(btRemove);
            pButtons.add(btUp);
            pButtons.add(btDown);
            final JPanel pTypes = new JPanel(new BorderLayout(0, 4));
            pTypes.add(new JScrollPane(lTypes), BorderLayout.CENTER);
            pTypes.add(pButtons, BorderLayout.SOUTH);
            pTypes.setPreferredSize(new Dimension(240, 0));

            final JScrollPane spForm = new JScrollPane(pForm);
            spForm.setBorder(BorderFactory.createEtchedBorder());
            spForm.getVerticalScrollBar().setUnitIncrement(16);
            final JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, pTypes, spForm);
            split.setBorder(null);
            split.setResizeWeight(0.25);

            add(split, BorderLayout.CENTER);
            if(below != null) {
                add(below, BorderLayout.SOUTH);
            }
        }

        List<TypeDraft> drafts() {
            return Collections.list(types.elements());
        }

        /** @return the type that has or had the name, null if none */
        TypeDraft draft(final String name) {
            for(final TypeDraft draft : drafts()) {
                if(name.equals(draft.original)) {
                    return draft;
                }
            }
            for(final TypeDraft draft : drafts()) {
                if(name.equals(draft.name)) {
                    return draft;
                }
            }
            return null;
        }

        /** @return e.g. "12 objects", "1 object", "1 evidence" */
        private String count(final int count) {
            return count + " " + (count==1 && !evidenceTypes ? "object" : things);
        }

        /** @return e.g. "12 objects", "was Person, 12 objects", "new" */
        String usedBy(final TypeDraft draft) {
            if(draft.original == null) {
                return "new";
            }
            final String used = count(usage.count(draft.original));
            return draft.original.equals(draft.name) ? used : "was " + draft.original + ", " + used;
        }

        void load(final List<Type> defs) {
            adjusting = true;
            try {
                types.clear();
                for(final Type def : defs) {
                    types.addElement(new TypeDraft(def.getName(), def.getName()));
                }
                for(final Type def : defs) {
                    final TypeDraft draft = draft(def.getName());
                    for(final Attribute attribute : def.getAttributes()) {
                        draft.attributes.add(new AttributeDraft(attribute.getName(), attribute.getName(),
                                attribute.isReference() ? draft(attribute.getValueType()) : attribute.getPrimitive(),
                                attribute.isRequired()));
                    }
                }
            } finally {
                adjusting = false;
            }
            lTypes.setSelectedIndex(types.isEmpty() ? -1 : 0);
            showForm(lTypes.getSelectedValue());
        }

        void select(final TypeDraft draft) {
            lTypes.setSelectedValue(draft, true);
            showForm(draft);
        }

        /** @return what was edited, to tell whether anything changed */
        String snapshot() {
            final StringBuilder text = new StringBuilder();
            for(final TypeDraft draft : drafts()) {
                text.append(draft.original).append('>').append(draft.name).append('{');
                for(final AttributeDraft attribute : draft.attributes) {
                    text.append(attribute.original).append('>').append(attribute.name).append(':')
                        .append(attribute.valueTypeName()).append(attribute.required ? "!" : "").append(',');
                }
                text.append('}');
            }
            return text.toString();
        }

        /** @throws InvalidInputException pointing at the first invalid name */
        List<Type> build() throws InvalidInputException {
            final String kind = evidenceTypes ? "Evidence types" : "Object types";
            final Set<String> typeNames = new HashSet<>();
            final List<Type> result = new ArrayList<>();
            for(final TypeDraft draft : drafts()) {
                if(!Schema.isTypeName(draft.name)) {
                    throw invalid(draft, draft, kind + ": the type name \"" + draft.name + "\" is no name.\n"
                            + Schema.NAME_RULE);
                }
                if(!typeNames.add(draft.name)) {
                    throw invalid(draft, draft, kind + ": there are two types " + draft.name + ".");
                }
                final Set<String> attributeNames = new HashSet<>();
                final List<Attribute> attributes = new ArrayList<>();
                for(final AttributeDraft attribute : draft.attributes) {
                    if(!Schema.isAttributeName(attribute.name)) {
                        throw invalid(draft, attribute, kind + ": the attribute name \"" + attribute.name
                                + "\" of " + draft.name + " is no name.\n" + Schema.NAME_RULE);
                    }
                    if(!attributeNames.add(attribute.name)) {
                        throw invalid(draft, attribute, kind + ": " + draft.name + " has two attributes "
                                + attribute.name + ".");
                    }
                    attributes.add(new Attribute(attribute.name, attribute.valueTypeName(),
                            evidenceTypes && attribute.required));
                }
                result.add(new Type(draft.name, attributes));
            }
            return result;
        }

        /** Shows the type with the invalid name. */
        InvalidInputException invalid(final TypeDraft draft, final Object named, final String message) {
            tabs.setSelectedComponent(this);
            select(draft);
            final JTextField nameField = nameFields.get(named);
            return new InvalidInputException(message, nameField!=null ? nameField : lTypes, null);
        }

        Renaming renaming() {
            final Map<String, String> typeRenames = new LinkedHashMap<>();
            final Map<String, Map<String, String>> attributeRenames = new LinkedHashMap<>();
            for(final TypeDraft draft : drafts()) {
                if(draft.original == null) {
                    continue;
                }
                typeRenames.put(draft.original, draft.name);
                final Map<String, String> renamed = new LinkedHashMap<>();
                for(final AttributeDraft attribute : draft.attributes) {
                    if(attribute.original != null) {
                        renamed.put(attribute.original, attribute.name);
                    }
                }
                attributeRenames.put(draft.original, renamed);
            }
            return new Renaming(typeRenames, attributeRenames);
        }



        String askTypeName(final String initial) {
            String text = initial;
            while(true) {
                final Object answer = JOptionPane.showInputDialog(this, "Name of the new type:",
                        "New type", JOptionPane.QUESTION_MESSAGE, null, null, text);
                if(answer == null) {
                    return null;
                }
                text = answer.toString().trim();
                boolean taken = false;
                for(final TypeDraft draft : drafts()) {
                    taken |= draft.name.equals(text);
                }
                if(Schema.isTypeName(text) && !taken) {
                    return text;
                }
                JOptionPane.showMessageDialog(this, taken ? "There is a type " + text + " already."
                        : Schema.NAME_RULE, "New type", JOptionPane.WARNING_MESSAGE);
            }
        }

        void onAddType() {
            final String name = askTypeName("");
            if(name != null) {
                final TypeDraft draft = new TypeDraft(null, name);
                types.addElement(draft);
                select(draft);
                onAddAttribute(draft);
            }
        }

        void onRemoveType() {
            final TypeDraft draft = lTypes.getSelectedValue();
            if(draft == null) {
                return;
            }
            final List<String> users = new ArrayList<>();
            for(final TypeDraft other : drafts()) {
                for(final AttributeDraft attribute : other.attributes) {
                    if(attribute.valueType == draft && other != draft) {
                        users.add(other.name + "." + attribute.name);
                    }
                }
            }
            if(!users.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Attributes refer to " + draft.name
                        + ", change them first:\n• " + String.join("\n• ", users),
                        "Remove type", JOptionPane.WARNING_MESSAGE);
                return;
            }
            final int index = lTypes.getSelectedIndex();
            types.removeElement(draft);
            if(!types.isEmpty()) {
                select(types.get(Math.min(index, types.size()-1)));
            } else {
                showForm(null);
            }
        }

        void onMoveType(final int step) {
            final int index = lTypes.getSelectedIndex();
            final int target = index + step;
            if(index<0 || target<0 || target>=types.size()) {
                return;
            }
            adjusting = true;
            try {
                final TypeDraft draft = types.remove(index);
                types.add(target, draft);
                lTypes.setSelectedIndex(target);
            } finally {
                adjusting = false;
            }
        }

        void onAddAttribute(final TypeDraft draft) {
            final AttributeDraft attribute = new AttributeDraft(null, "", Primitive.TEXT, false);
            draft.attributes.add(attribute);
            showForm(draft);
            final JTextField tf = nameFields.get(attribute);
            if(tf != null) {
                SwingUtilities.invokeLater(tf::requestFocusInWindow);
            }
        }

        void onMoveAttribute(final TypeDraft draft, final AttributeDraft attribute, final int step) {
            final int index = draft.attributes.indexOf(attribute);
            final int target = index + step;
            if(target>=0 && target<draft.attributes.size()) {
                draft.attributes.remove(index);
                draft.attributes.add(target, attribute);
                showForm(draft);
            }
        }

        void onRemoveAttribute(final TypeDraft draft, final AttributeDraft attribute) {
            draft.attributes.remove(attribute);
            showForm(draft);
        }



        void showForm(final TypeDraft draft) {
            shown = draft;
            nameFields.clear();
            pForm.removeAll();
            btRemove.setEnabled(editable && draft!=null);
            btUp.setEnabled(editable && draft!=null);
            btDown.setEnabled(editable && draft!=null);
            btAdd.setEnabled(editable);
            final GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(3, 6, 3, 6);
            c.anchor = GridBagConstraints.LINE_START;
            c.gridx = 0;
            c.gridy = 0;
            if(draft == null) {
                if(editable && types.isEmpty()) {
                    for(final String line : new String[]{
                            "No " + (evidenceTypes ? "evidence" : "object") + " types yet: ＋ adds one,",
                            "Import… reads them from a schema file."}) {
                        final JLabel lEmpty = new JLabel(line);
                        lEmpty.setForeground(Color.decode(MUTED));
                        pForm.add(lEmpty, c);
                        ++c.gridy;
                    }
                }
                pForm.revalidate();
                pForm.repaint();
                return;
            }

            //type
            final JLabel lType = new JLabel("Type");
            lType.setFont(lType.getFont().deriveFont(Font.BOLD));
            pForm.add(lType, c);
            final JTextField tfType = new JTextField(draft.name, 18);
            tfType.setFont(tfType.getFont().deriveFont(Font.BOLD));
            tfType.setEditable(editable);
            onText(tfType, text -> {
                draft.name = text;
                lTypes.repaint();
            });
            nameFields.put(draft, tfType);
            c.gridx = 1;
            c.gridwidth = 2;
            c.fill = GridBagConstraints.HORIZONTAL;
            pForm.add(tfType, c);
            c.gridwidth = 1;
            c.fill = GridBagConstraints.NONE;

            //attributes
            c.gridy = 1;
            final String[] headers = evidenceTypes
                    ? new String[]{"Attribute", "Value", "Required", "Used by"}
                    : new String[]{"Attribute", "Value", "Used by"};
            for(int i=0; i<headers.length; ++i) {
                c.gridx = i;
                final JLabel header = new JLabel(headers[i]);
                header.setFont(header.getFont().deriveFont(Font.BOLD));
                pForm.add(header, c);
            }
            for(final AttributeDraft attribute : draft.attributes) {
                ++c.gridy;
                c.gridx = 0;
                c.weightx = 0.6;
                c.fill = GridBagConstraints.HORIZONTAL;
                final JTextField tfName = new JTextField(attribute.name, 14);
                tfName.setEditable(editable);
                onText(tfName, text -> attribute.name = text);
                nameFields.put(attribute, tfName);
                pForm.add(tfName, c);

                c.gridx = 1;
                c.weightx = 0.4;
                pForm.add(valueTypeCombo(attribute), c);
                c.weightx = 0;
                c.fill = GridBagConstraints.NONE;
                if(evidenceTypes) {
                    c.gridx = 2;
                    final JCheckBox cbRequired = new JCheckBox("", attribute.required);
                    cbRequired.setToolTipText("Evidence of this type can't be stored without it");
                    cbRequired.setEnabled(editable);
                    cbRequired.addActionListener(e -> attribute.required = cbRequired.isSelected());
                    pForm.add(cbRequired, c);
                }
                c.gridx = headers.length - 1;
                final int used = draft.original!=null && attribute.original!=null
                        ? usage.count(draft.original, attribute.original) : 0;
                final JLabel lUsed = new JLabel(attribute.original==null || draft.original==null ? "new"
                        : used + (attribute.original.equals(attribute.name) ? "" : ", was " + attribute.original));
                lUsed.setToolTipText(attribute.original==null ? "Added now"
                        : "In " + count(used) + ", renaming it renames it there too");
                pForm.add(lUsed, c);

                c.gridx = headers.length;
                final JButton btAttributeUp = small("˄", "Up");
                final JButton btAttributeDown = small("˅", "Down");
                final JButton btAttributeRemove = small("－", "Remove the attribute " + attribute.name);
                btAttributeUp.addActionListener(e -> onMoveAttribute(draft, attribute, -1));
                btAttributeDown.addActionListener(e -> onMoveAttribute(draft, attribute, 1));
                btAttributeRemove.addActionListener(e -> onRemoveAttribute(draft, attribute));
                final JPanel pButtons = new JPanel(new GridLayout(1, 0, 2, 0));
                for(final JButton button : new JButton[]{btAttributeUp, btAttributeDown, btAttributeRemove}) {
                    button.setEnabled(editable);
                    pButtons.add(button);
                }
                pForm.add(pButtons, c);
            }

            ++c.gridy;
            c.gridx = 0;
            c.gridwidth = 2;
            final JButton btAttribute = small("＋ Attribute",
                    "Add an attribute to " + draft.name);
            btAttribute.setEnabled(editable);
            btAttribute.addActionListener(e -> onAddAttribute(draft));
            pForm.add(btAttribute, c);
            ++c.gridy;
            c.weighty = 1;
            c.weightx = 1;
            pForm.add(Box.createGlue(), c);
            pForm.revalidate();
            pForm.repaint();
        }

        JComboBox<Object> valueTypeCombo(final AttributeDraft attribute) {
            final DefaultComboBoxModel<Object> model = new DefaultComboBoxModel<>();
            for(final Primitive primitive : Primitive.values()) {
                model.addElement(primitive);
            }
            if(!evidenceTypes) {
                for(final TypeDraft draft : drafts()) {
                    model.addElement(draft);
                }
            }
            model.setSelectedItem(attribute.valueType);
            final JComboBox<Object> combo = new JComboBox<>(model);
            combo.setRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(final JList<?> list, final Object value,
                        final int index, final boolean selected, final boolean focused) {
                    return super.getListCellRendererComponent(list, value instanceof TypeDraft
                            ? "→ " + ((TypeDraft)value).name : String.valueOf(value),
                            index, selected, focused);
                }
            });
            combo.setToolTipText(evidenceTypes ? "Text or date"
                    : "Text, date or a reference to an object of a type");
            combo.setEnabled(editable);
            combo.addActionListener(e -> attribute.valueType = combo.getSelectedItem());
            return combo;
        }

        /** @return the types and attributes objects use that the schema hasn't got, changing nothing */
        Addition fromUsage() {
            final Addition addition = new Addition();
            for(final String typeName : usage.getTypes()) {
                if(draft(typeName) != null) {
                    continue;
                }
                if(Schema.isTypeName(typeName)) {
                    addition.types.add(typeName);
                } else {
                    addition.skipped.add(typeName + ": not a name");
                }
            }
            for(final String typeName : usage.getTypes()) {
                final TypeDraft draft = draft(typeName);
                if(draft==null && !addition.types.contains(typeName)) {
                    continue;
                }
                for(final String attribute : usage.getAttributes(typeName)) {
                    if(draft!=null && draft.attribute(attribute)!=null) {
                        continue;
                    }
                    final String valueType = usage.getValueType(typeName, attribute);
                    final Object resolved = valueType==null ? null
                            : Primitive.of(valueType)!=null ? Primitive.of(valueType)
                            : draft(valueType)!=null ? draft(valueType)
                            : addition.types.contains(valueType) ? valueType : null;
                    if(!Schema.isAttributeName(attribute)) {
                        addition.skipped.add(typeName + "." + attribute + ": not a name");
                    } else if(resolved == null) {
                        addition.skipped.add(typeName + "." + attribute + (valueType==null
                                ? ": only points to missing objects"
                                : ": it refers to " + valueType + ", which is not a name"));
                    } else {
                        addition.attributes.computeIfAbsent(draft!=null ? draft : typeName,
                                k -> new LinkedHashMap<>()).put(attribute, resolved);
                    }
                }
            }
            return addition;
        }

        /** Adds what {@link #fromUsage} found. */
        void apply(final Addition addition) {
            final Map<String, TypeDraft> added = new LinkedHashMap<>();
            for(final String typeName : addition.types) {
                final TypeDraft draft = new TypeDraft(typeName, typeName);
                added.put(typeName, draft);
                types.addElement(draft);
            }
            addition.attributes.forEach((owner, newAttributes) -> {
                final TypeDraft draft = owner instanceof TypeDraft ? (TypeDraft)owner : added.get(owner);
                newAttributes.forEach((attribute, valueType) -> draft.attributes.add(new AttributeDraft(
                        attribute, attribute, valueType instanceof String ? added.get(valueType) : valueType, false)));
            });
            lTypes.repaint();
            showForm(shown);
        }
    }



    private final Schema initial;
    private final List<Evidence> evidence;
    private final JTabbedPane tabs = new JTabbedPane();
    private final JButton btFromUsage = new JButton("Add what objects use");
    private final JButton btImport = new JButton("Import…");
    private final JButton btExport = new JButton("Export…");
    private final TypesPanel objectTypesPanel, evidenceTypesPanel;
    private String initialSnapshot = "";
    private boolean editable = true;



    /**
     * @param schema schema to edit
     * @param evidence all evidence: renames happen in it, what it and its
     *        objects have is counted, and can be added to the object types
     */
    public SchemaEditor(final Schema schema, final List<Evidence> evidence) {
        super(new BorderLayout());
        this.initial = schema;
        this.evidence = new ArrayList<>(evidence);
        final Usage objectUsage = Usage.ofObjects(evidence);

        btFromUsage.setToolTipText("<html>Adds the types objects have that the schema hasn't got,"
                + "<br>and the attributes objects have to their types</html>");
        btFromUsage.setEnabled(!objectUsage.getTypes().isEmpty());
        btFromUsage.addActionListener(e -> onFromUsage());
        final JPanel pUsage = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
        pUsage.add(btFromUsage);

        objectTypesPanel = new TypesPanel(false, objectUsage, pUsage);
        evidenceTypesPanel = new TypesPanel(true, Usage.ofEvidence(evidence), null);
        tabs.addTab("Object types", null, objectTypesPanel, "What evidence states: persons, events, …");
        tabs.addTab("Evidence types", null, evidenceTypesPanel, "What evidence is: church records, …");
        add(Help.corner(tabs, Help.Topic.SCHEMA), BorderLayout.CENTER);

        btImport.setToolTipText("Replaces the types here by those of a schema file");
        btImport.addActionListener(e -> onImport());
        btExport.setToolTipText("Saves the types as they are here to a schema file");
        btExport.addActionListener(e -> onExport());
        final JPanel pFile = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 6));
        pFile.add(btImport);
        pFile.add(btExport);
        add(pFile, BorderLayout.SOUTH);
        setBorder(BorderFactory.createEmptyBorder(6, 6, 0, 6));

        final Rectangle screen = GraphicsEnvironment.isHeadless() ? new Rectangle(1920, 1080)
                : GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setPreferredSize(new Dimension(Math.min(980, screen.width * 80 / 100),
                                       Math.min(640, screen.height * 75 / 100)));
        load(schema);
    }



    private static JButton small(final String text, final String toolTip) {
        final JButton button = new JButton(text);
        button.setToolTipText(toolTip);
        button.setMargin(new Insets(1, 6, 1, 6));
        return button;
    }

    /** Calls back with the trimmed text on every change. */
    private static void onText(final JTextField textField, final Consumer<String> changed) {
        textField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(final DocumentEvent e) {
                changed.accept(textField.getText().trim());
            }
            @Override
            public void removeUpdate(final DocumentEvent e) {
                changed.accept(textField.getText().trim());
            }
            @Override
            public void changedUpdate(final DocumentEvent e) { }
        });
    }

    private void load(final Schema schema) {
        replace(schema);
        initialSnapshot = snapshot();
    }

    /**
     * Replaces the types being edited, as Import… does. What objects and
     * evidence have is counted by the names in the schema, nothing is renamed.
     */
    void replace(final Schema schema) {
        objectTypesPanel.load(schema.getObjectTypes());
        evidenceTypesPanel.load(schema.getEvidenceTypes());
    }

    private void onImport() {
        final Schema schema = SchemaFiles.open(this);
        if(schema == null) {
            return;
        }
        final int count = objectTypesPanel.types.size() + evidenceTypesPanel.types.size();
        if(count > 0) {
            final Object[] options = {"Replace", "Cancel"};
            if(JOptionPane.showOptionDialog(this, "Replace the " + (count==1 ? "type" : count + " types")
                    + " here by those of the file?", "Import schema", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.QUESTION_MESSAGE, null, options, options[0]) != 0) {
                return;
            }
        }
        replace(schema);
    }

    private void onExport() {
        try {
            final Schema schema = build();
            if(schema.isEmpty()) {
                JOptionPane.showMessageDialog(this, "There are no types to export yet.",
                        "Export schema", JOptionPane.INFORMATION_MESSAGE);
            } else {
                SchemaFiles.save(this, schema);
            }
        } catch(final InvalidInputException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid input", JOptionPane.ERROR_MESSAGE);
            ex.getComponent().requestFocusInWindow();
        }
    }

    private String snapshot() {
        return objectTypesPanel.snapshot() + "|" + evidenceTypesPanel.snapshot();
    }

    /** Shows what objects use that the schema hasn't got, and adds it if the user confirms. */
    private void onFromUsage() {
        final Addition addition = fromUsage();
        final String title = btFromUsage.getText();
        if(addition.isEmpty()) {
            JOptionPane.showMessageDialog(this, "The schema has all types and attributes objects use."
                    + (addition.skipped.isEmpty() ? "" : "\n\n" + addition.describe()),
                    title, JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        final Object[] options = {"Add", "Cancel"};
        if(JOptionPane.showOptionDialog(this, addition.describe(), title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE, null, options, options[0]) == 0) {
            apply(addition);
        }
    }

    /** @return what "Add what objects use" would add */
    Addition fromUsage() {
        return objectTypesPanel.fromUsage();
    }

    /** Adds to the object types what {@link #fromUsage()} found. */
    void apply(final Addition addition) {
        objectTypesPanel.apply(addition);
    }

    /** @return the evidence or object type that has or had the name, null if none */
    TypeDraft draft(final boolean evidenceType, final String name) {
        return (evidenceType ? evidenceTypesPanel : objectTypesPanel).draft(name);
    }

    /** Adds a type at the end, as ＋ does. */
    void add(final boolean evidenceType, final TypeDraft draft) {
        (evidenceType ? evidenceTypesPanel : objectTypesPanel).types.addElement(draft);
    }



    @Override
    public void setEditable(final boolean editable) {
        this.editable = editable;
        btFromUsage.setVisible(editable);
        btImport.setVisible(editable);
        objectTypesPanel.showForm(objectTypesPanel.shown);
        evidenceTypesPanel.showForm(evidenceTypesPanel.shown);
    }

    @Override
    public boolean isDirty() {
        return !snapshot().equals(initialSnapshot);
    }

    /**
     * @return the schema as edited
     * @throws InvalidInputException if a name is invalid or taken
     */
    private Schema build() throws InvalidInputException {
        final List<Type> objectTypes = objectTypesPanel.build();
        final List<Type> evidenceTypes = evidenceTypesPanel.build();
        if(objectTypes.equals(initial.getObjectTypes()) && evidenceTypes.equals(initial.getEvidenceTypes())) {
            return initial; //as it was written
        }
        try {
            return Schema.of(evidenceTypes, objectTypes);
        } catch(final SchemaException ex) { //built from valid names and types
            throw new InvalidInputException(ex.getMessage(), tabs, ex);
        }
    }

    /**
     * @return the schema with the renames to make in the evidence
     * @throws InvalidInputException if a name is invalid or taken, or objects
     *         or evidence would get an attribute twice
     */
    @Override
    public SchemaChange get() throws InvalidInputException {
        final Schema schema = build();
        final Renaming objectRenaming = objectTypesPanel.renaming();
        final Renaming evidenceRenaming = evidenceTypesPanel.renaming();
        final List<String> objectClashes = objectRenaming.getObjectClashes(evidence);
        if(!objectClashes.isEmpty()) {
            tabs.setSelectedComponent(objectTypesPanel);
            throw new InvalidInputException(clashes("These objects would have an attribute twice",
                    objectClashes), tabs, null);
        }
        final List<String> evidenceClashes = evidenceRenaming.getEvidenceClashes(evidence);
        if(!evidenceClashes.isEmpty()) {
            tabs.setSelectedComponent(evidenceTypesPanel);
            throw new InvalidInputException(clashes("This evidence would have an attribute twice",
                    evidenceClashes), tabs, null);
        }
        return new SchemaChange(schema, evidenceRenaming, objectRenaming);
    }

    private static String clashes(final String intro, final List<String> clashes) {
        return intro + ", rename differently or describe them first:\n• "
                + String.join("\n• ", clashes.subList(0, Math.min(10, clashes.size())))
                + (clashes.size()>10 ? "\n…" : "");
    }

    /** Starts over with the schema of the change; the renames in it are forgotten. */
    @Override
    public void set(final SchemaChange change) {
        load(change.getSchema());
    }
}
