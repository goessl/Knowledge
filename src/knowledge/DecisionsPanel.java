package knowledge;

import betterswing.collections.ListModifications;
import betterswing.collections.lists.ArrayListModel;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import knowledge.evidence.Describer;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.graph.Decision;
import knowledge.graph.InstanceKey;



/**
 * Lists the manual merge decisions, to take some back.
 */
public class DecisionsPanel extends JPanel implements EditorComponent<List<Decision>> {

    private final Project project;
    private final ArrayListModel<Decision> decisions = new ArrayListModel<>();
    private final JList<Decision> lDecisions = new JList<>(decisions);
    private final JButton btRemove = new JButton("－");
    private List<Decision> initial = new ArrayList<>();



    public DecisionsPanel(final Project project) {
        super(new BorderLayout(4, 8));
        this.project = project;
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        lDecisions.setVisibleRowCount(14);
        lDecisions.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list,
                    final Object value, final int index,
                    final boolean isSelected, final boolean cellHasFocus) {
                return super.getListCellRendererComponent(list,
                        describe((Decision)value), index, isSelected, cellHasFocus);
            }
        });
        final JScrollPane scroll = new JScrollPane(lDecisions);
        scroll.setPreferredSize(new java.awt.Dimension(640, 300));
        add(scroll, BorderLayout.CENTER);
        btRemove.setToolTipText("Remove");
        btRemove.addActionListener(e ->
                ListModifications.remove(decisions, lDecisions.getSelectedIndices()));
        final JPanel pControls = new JPanel(new GridLayout(0, 1));
        pControls.add(btRemove);
        final JPanel pEast = new JPanel(new BorderLayout());
        pEast.add(pControls, BorderLayout.NORTH);
        pEast.add(Help.button(Help.Topic.DECISIONS), BorderLayout.SOUTH);
        Help.install(this, Help.Topic.DECISIONS);
        add(pEast, BorderLayout.EAST);
    }



    private String describe(final InstanceKey key) {
        final Evidence evidence = project.getEvidence(key.getEvidenceId());
        final Instance instance = project.getInstance(key);
        if(evidence==null || instance==null) {
            return "(missing)";
        }
        return Describer.summary(project.getSchema(), instance) + " in " + evidence;
    }

    private String describe(final Decision decision) {
        return describe(decision.getFirst())
                + (decision.getKind()==Decision.Kind.SAME ? "   ≡   " : "   ≠   ")
                + describe(decision.getSecond());
    }



    @Override
    public void setEditable(final boolean editable) {
        btRemove.setVisible(editable);
    }

    @Override
    public boolean isDirty() {
        return !decisions.equals(initial);
    }

    @Override
    public List<Decision> get() {
        return new ArrayList<>(decisions);
    }

    @Override
    public void set(final List<Decision> value) {
        initial = value!=null ? new ArrayList<>(value) : new ArrayList<Decision>();
        decisions.clear();
        decisions.addAll(initial);
    }



    public static Confirmed<List<Decision>>
        showEditDialog(final Component parent, final Project project) {
        return EditorDialog.showEditDialog(parent, "Manual decisions",
                new DecisionsPanel(project), project.getDecisions());
    }
}
