package knowledge.graph;

import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import betterswing.editor.InvalidInputException;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import knowledge.Help;
import knowledge.evidence.Describer;
import knowledge.schema.Schema;



/**
 * Chooses the objects of an entity that are something else.
 */
public class SeparatePanel extends JPanel implements EditorComponent<Set<InstanceKey>> {

    private final List<Member> members;
    private final List<JCheckBox> boxes = new ArrayList<>();



    public SeparatePanel(final Schema schema, final Entity entity) {
        super(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        members = entity.getMembers();
        final JPanel pHeader = new JPanel(new BorderLayout(8, 0));
        pHeader.add(new JLabel("Not the same as the others:"), BorderLayout.CENTER);
        pHeader.add(Help.button(Help.Topic.DECISIONS), BorderLayout.EAST);
        Help.install(this, Help.Topic.DECISIONS);
        add(pHeader, BorderLayout.NORTH);
        final JPanel pBoxes = new JPanel(new GridLayout(0, 1));
        for(final Member member : members) {
            final JCheckBox box = new JCheckBox(member.getEvidence() + ":  "
                    + Describer.summary(schema, member.getInstance()));
            boxes.add(box);
            pBoxes.add(box);
        }
        final JScrollPane scroll = new JScrollPane(pBoxes);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        final Dimension size = scroll.getPreferredSize(); //a village may be stated by hundreds
        scroll.setPreferredSize(new Dimension(Math.min(size.width + 20, 900), Math.min(size.height, 400)));
        add(scroll, BorderLayout.CENTER);
    }



    @Override
    public void setEditable(final boolean editable) {
        for(final JCheckBox box : boxes) {
            box.setEnabled(editable);
        }
    }

    @Override
    public boolean isDirty() {
        for(final JCheckBox box : boxes) {
            if(box.isSelected()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Set<InstanceKey> get() throws InvalidInputException {
        final Set<InstanceKey> keys = new LinkedHashSet<>();
        for(int i=0; i<members.size(); ++i) {
            if(boxes.get(i).isSelected()) {
                keys.add(members.get(i).getKey());
            }
        }
        if(keys.isEmpty() || keys.size()==members.size()) {
            throw new InvalidInputException(
                    "Tick some objects, but not all of them.", boxes.get(0), null);
        }
        return keys;
    }

    @Override
    public void set(final Set<InstanceKey> keys) {
        final Set<InstanceKey> selected = keys!=null ? keys : Collections.<InstanceKey>emptySet();
        for(int i=0; i<members.size(); ++i) {
            boxes.get(i).setSelected(selected.contains(members.get(i).getKey()));
        }
    }



    public static Confirmed<Set<InstanceKey>>
        showDialog(final Component parent, final Schema schema, final Entity entity) {
        return EditorDialog.showEditDialog(parent, "Separate " + entity,
                new SeparatePanel(schema, entity));
    }
}
