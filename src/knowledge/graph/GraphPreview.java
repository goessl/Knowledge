package knowledge.graph;

import knowledge.evidence.Image;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.ToolTipManager;
import knowledge.evidence.Evidence;
import knowledge.evidence.Snippet;
import knowledge.schema.Schema;



/**
 * Small graph of what one evidence states on its own, before it's merged
 * with anything: a box per object, arrows for its references. Drawn like the
 * project's graph.
 */
public class GraphPreview extends JPanel {

    private static final String EVIDENCE_ID = "preview";

    private final GraphCanvas canvas;
    private KnowledgeGraph graph = KnowledgeGraph.EMPTY;
    private Schema schema = null;
    private Snippet snippet = null;
    private IntConsumer selectionListener = id -> { };
    private boolean adjusting = false;



    public GraphPreview() {
        super(new BorderLayout());
        canvas = new GraphCanvas(new GraphCanvas.Callback() {
            @Override
            public void selectionChanged() {
                final List<Entity> selection = canvas.getSelectedEntities();
                if(!adjusting && selection.size()==1) {
                    selectionListener.accept(selection.get(0).getKey().getInstanceId());
                }
            }
            @Override
            public void popup(final int x, final int y) {
                final JPopupMenu menu = new JPopupMenu();
                final JMenuItem fit = new JMenuItem("Fit");
                fit.addActionListener(e -> canvas.fitAndKeep());
                menu.add(fit);
                final JMenuItem layout = new JMenuItem("Re-layout");
                layout.addActionListener(e -> canvas.relayout());
                menu.add(layout);
                menu.show(canvas, x, y);
            }
            @Override
            public void activated(final Entity entity, final int x, final int y) {
                selectionListener.accept(entity.getKey().getInstanceId());
            }
        });
        canvas.setBadgesShown(false);
        canvas.setLayered(true);
        ToolTipManager.sharedInstance().unregisterComponent(canvas); //they'd only say "1 evidence"
        canvas.setPreferredSize(new Dimension(320, 220));
        add(canvas, BorderLayout.CENTER);
    }



    /**
     * Shows the objects, keeping the boxes of unchanged ones where they are.
     */
    public void setSnippet(final Schema schema, final Snippet snippet) {
        if(Objects.equals(this.schema, schema) && Objects.equals(this.snippet, snippet)) {
            return; //e.g. only the selection changed: don't disturb a drag
        }
        this.schema = schema;
        this.snippet = snippet;
        graph = Merger.merge(schema, Collections.singletonList(
                new Evidence(EVIDENCE_ID, null, Image.NONE, null, Collections.<String, Object>emptyMap(), snippet)),
                Collections.<Decision>emptyList());
        canvas.setGraph(graph, GraphCanvas.typeColors(schema));
    }

    /** @param instanceId object to select, -1 for none */
    public void setSelectedInstance(final int instanceId) {
        adjusting = true;
        try {
            canvas.setSelected(graph.getEntity(new InstanceKey(EVIDENCE_ID, instanceId)));
        } finally {
            adjusting = false;
        }
    }

    /** @param listener called with the id of the object the user selects */
    public void setSelectionListener(final IntConsumer listener) {
        selectionListener = listener!=null ? listener : id -> { };
    }
}
