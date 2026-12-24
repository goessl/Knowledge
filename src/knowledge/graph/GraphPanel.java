package knowledge.graph;

import betterswing.editor.Confirmed;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeListener;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JToolBar;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import knowledge.Project;
import knowledge.Search;
import knowledge.SqlExceptions;
import knowledge.evidence.Describer;
import knowledge.evidence.Evidence;
import static knowledge.evidence.Describer.escape;



/**
 * The knowledge of a {@link Project} as a graph, recomputed whenever the
 * project changes, with the evidence of the selected entity, buttons to merge
 * and separate by hand and, on request, the list of entities whose evidence
 * conflicts.
 */
public class GraphPanel extends JPanel {

    /** of what conflicts */
    public static final Color CONFLICT_COLOR = new Color(0xbe, 0, 0);
    /** longer menus wouldn't fit the screen */
    private static final int MAX_MENU_ITEMS = 25;

    private final GraphCanvas canvas;
    private final JEditorPane epDetails = new JEditorPane("text/html", "");
    private final JLabel lStatus = new JLabel();
    private final JLabel lStatusConflicts = new JLabel();
    private final JButton btMerge = new JButton("Merge selected");
    private final JButton btSeparate = new JButton("Separate…");
    private final DefaultListModel<Entity> conflicts = new DefaultListModel<>();
    private final JList<Entity> lConflicts = new JList<>(conflicts);
    private final JLabel lConflictsHeader = new JLabel();
    private final JPanel pConflicts = new JPanel(new BorderLayout(0, 4));
    private boolean showingConflicts = false;
    private final List<ChangeListener> selectionListeners = new ArrayList<>();

    private Project project = null;
    private KnowledgeGraph graph = KnowledgeGraph.EMPTY;
    private boolean refreshPending = false;
    private Consumer<InstanceKey> evidenceOpener = key -> { };
    private Search search = Search.NONE;
    /** the entities matching the search, in graph order; empty without search */
    private List<Entity> matches = Collections.emptyList();
    /** of the match revealed last, -1 if none */
    private int matchIndex = -1;
    private Runnable changeListener = () -> { };

    private final ListDataListener listListener = new ListDataListener() {
        @Override
        public void intervalAdded(final ListDataEvent e) {
            scheduleRefresh();
        }
        @Override
        public void intervalRemoved(final ListDataEvent e) {
            scheduleRefresh();
        }
        @Override
        public void contentsChanged(final ListDataEvent e) {
            scheduleRefresh();
        }
    };
    private final PropertyChangeListener schemaListener = e -> {
        if(Project.SCHEMA_PROPERTY.equals(e.getPropertyName())) {
            scheduleRefresh();
        }
    };



    public GraphPanel() {
        super(new BorderLayout());
        canvas = new GraphCanvas(new GraphCanvas.Callback() {
            @Override
            public void selectionChanged() {
                onSelectionChanged();
            }
            @Override
            public void activated(final Entity entity, final int x, final int y) {
                openEvidence(entity, canvas, x, y);
            }
        });

        final JToolBar tbTools = new JToolBar();
        tbTools.setFloatable(false);
        final JButton btFit = new JButton("Fit");
        btFit.setToolTipText("Show the whole graph");
        btFit.addActionListener(e -> canvas.fitAndKeep());
        final JButton btLayout = new JButton("Re-layout");
        btLayout.setToolTipText("Unpin all boxes and lay them out again");
        btLayout.addActionListener(e -> canvas.relayout());
        btMerge.setToolTipText("<html>The selected entities are the same, even if their evidence conflicts."
                + "<br>Ctrl+click to select several.</html>");
        btMerge.addActionListener(e -> mergeSelected());
        btSeparate.setToolTipText("Some objects merged into the selected entity are something else");
        btSeparate.addActionListener(e -> separateSelected());
        tbTools.add(btFit);
        tbTools.add(btLayout);
        tbTools.addSeparator();
        tbTools.add(btMerge);
        tbTools.add(btSeparate);
        tbTools.add(Box.createHorizontalGlue());
        tbTools.add(lStatus);
        tbTools.add(lStatusConflicts);
        tbTools.add(Box.createHorizontalStrut(6));
        lStatusConflicts.setForeground(CONFLICT_COLOR);

        epDetails.setEditable(false);
        epDetails.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        epDetails.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        epDetails.addHyperlinkListener(e -> {
            if(e.getEventType() == HyperlinkEvent.EventType.ACTIVATED) {
                onLink(e.getDescription());
            }
        });

        //review list of conflicts, beside the graph
        lConflicts.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lConflicts.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value,
                    final int index, final boolean selected, final boolean focused) {
                //light colors only on the dark selection of a focused list
                final boolean inverse = selected && list.isFocusOwner();
                super.getListCellRendererComponent(list, conflictHtml((Entity)value, inverse),
                        index, selected, focused);
                if(selected && !inverse) {
                    setForeground(list.getForeground());
                }
                setBorder(BorderFactory.createEmptyBorder(3, 4, 3, 4));
                return this;
            }
        });
        lConflicts.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(final FocusEvent e) {
                lConflicts.repaint();
            }
            @Override
            public void focusLost(final FocusEvent e) {
                lConflicts.repaint();
            }
        });
        lConflicts.addListSelectionListener(e -> {
            final Entity entity = lConflicts.getSelectedValue();
            if(!e.getValueIsAdjusting() && !showingConflicts && entity!=null) {
                canvas.reveal(entity);
            }
        });
        lConflicts.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent e) {
                final Entity entity = lConflicts.getSelectedValue();
                if(e.getClickCount()==2 && SwingUtilities.isLeftMouseButton(e) && entity!=null) {
                    openEvidence(entity, lConflicts, e.getX(), e.getY());
                }
            }
        });
        lConflictsHeader.setBorder(BorderFactory.createEmptyBorder(4, 4, 0, 4));
        pConflicts.add(lConflictsHeader, BorderLayout.NORTH);
        pConflicts.add(new JScrollPane(lConflicts), BorderLayout.CENTER);
        pConflicts.setPreferredSize(new Dimension(280, 0));
        pConflicts.setVisible(false);
        final JPanel pGraph = new JPanel(new BorderLayout());
        pGraph.add(pConflicts, BorderLayout.WEST);
        pGraph.add(canvas, BorderLayout.CENTER);

        final JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                pGraph, new JScrollPane(epDetails));
        split.setResizeWeight(0.75);
        split.setBorder(null);
        add(tbTools, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);

        onSelectionChanged();
    }



    public void setProject(final Project project) {
        if(this.project != null) {
            this.project.getEvidence().removeListDataListener(listListener);
            this.project.getDecisions().removeListDataListener(listListener);
            this.project.removePropertyChangeListener(schemaListener);
        }
        this.project = project;
        if(project != null) {
            project.getEvidence().addListDataListener(listListener);
            project.getDecisions().addListDataListener(listListener);
            project.addPropertyChangeListener(schemaListener);
        }
        refresh();
    }

    /**
     * @param opener called with an instance to show in its evidence, e.g. on
     *        double click
     */
    public void setEvidenceOpener(final Consumer<InstanceKey> opener) {
        this.evidenceOpener = opener!=null ? opener : key -> { };
    }

    public void setHighlightedEvidence(final Set<String> evidenceIds) {
        canvas.setHighlightedEvidence(evidenceIds);
    }

    public List<Entity> getSelectedEntities() {
        return canvas.getSelectedEntities();
    }

    public void addSelectionListener(final ChangeListener listener) {
        selectionListeners.add(listener);
    }



    /** Fades the entities not matching the search, {@link Search#NONE} shows all. */
    public void setSearch(final Search search) throws NullPointerException {
        if(!search.equals(this.search)) {
            this.search = Objects.requireNonNull(search);
            matchIndex = -1;
            updateMatches();
        }
    }

    /**
     * @param listener called when the graph or the entities matching the
     *        search changed, e.g. after edits: for {@link #getMatchCount} and
     *        {@link #getConflictCount}
     */
    public void setChangeListener(final Runnable listener) {
        changeListener = listener!=null ? listener : () -> { };
    }

    /** @return how many entities match the search, 0 without search */
    public int getMatchCount() {
        return matches.size();
    }

    /** @return the position of the match revealed last, 1 for the first; 0 if none */
    public int getRevealedMatch() {
        return matchIndex + 1;
    }

    /**
     * Selects the next or previous entity matching the search and moves it
     * into view.
     *
     * @param step 1 for the next, -1 for the previous
     * @return its position among the matches, 1 for the first; 0 if none
     *         matches
     */
    public int revealMatch(final int step) {
        if(matches.isEmpty()) {
            return 0;
        }
        matchIndex = matchIndex<0 ? (step>0 ? 0 : matches.size()-1)
                     : Math.floorMod(matchIndex + step, matches.size());
        canvas.reveal(matches.get(matchIndex));
        return matchIndex + 1;
    }

    private void updateMatches() {
        if(search.isEmpty()) {
            matches = Collections.emptyList();
            canvas.setMatches(null);
        } else {
            final List<Entity> found = new ArrayList<>();
            for(final Entity entity : graph.getEntities()) {
                if(search.matches(entity)) {
                    found.add(entity);
                }
            }
            matches = found;
            canvas.setMatches(new HashSet<>(found));
        }
        if(matchIndex >= matches.size()) {
            matchIndex = -1;
        }
        changeListener.run();
    }



    /** Coalesces the many events of one user action into one merge. */
    private void scheduleRefresh() {
        if(!refreshPending) {
            refreshPending = true;
            SwingUtilities.invokeLater(() -> {
                refreshPending = false;
                refresh();
            });
        }
    }

    private void refresh() {
        graph = project!=null ? project.merge() : KnowledgeGraph.EMPTY;
        canvas.setGraph(graph, project!=null
                ? GraphCanvas.typeColors(project.getSchema())
                : Collections.emptyMap());
        showConflicts();
        lStatus.setText(count(graph.getEntities().size(), "entity", "entities") + " from "
                + count(graph.getInstanceCount(), "object", "objects") + " in "
                + graph.getEvidenceCount() + " evidence");
        lStatusConflicts.setText(conflicts.isEmpty() ? "" : " · " + conflicts.size() + " with conflicts");
        updateMatches(); //tells the change listener
        onSelectionChanged();
    }

    /** @return e.g. "1 object" or "2 objects" */
    static String count(final int count, final String singular, final String plural) {
        return count + " " + (count==1 ? singular : plural);
    }

    /** Shows or hides the list of entities whose evidence conflicts, beside the graph. */
    public void setConflictsShown(final boolean shown) {
        pConflicts.setVisible(shown);
        revalidate();
    }

    /** @return how many entities have conflicting evidence */
    public int getConflictCount() {
        return conflicts.size();
    }

    /** Lists the entities with conflicts anew, keeping the selected one. */
    private void showConflicts() {
        final Entity selected = lConflicts.getSelectedValue();
        final Entity reselected = selected!=null ? graph.getEntity(selected.getKey()) : null;
        showingConflicts = true;
        try {
            conflicts.clear();
            for(final Entity entity : graph.getEntities()) {
                if(entity.hasConflict()) {
                    conflicts.addElement(entity);
                }
            }
            if(reselected != null) {
                lConflicts.setSelectedValue(reselected, true);
            }
        } finally {
            showingConflicts = false;
        }
        final int count = conflicts.size();
        lConflictsHeader.setText(count==0 ? "<html><b>No evidence conflicts</b></html>"
                : "<html><b>" + count(count, "entity", "entities") + "</b> with conflicting evidence</html>");
    }

    /** @return e.g. "Person: Paul Huber" and below "birth: 1820 ≠ 1821" */
    private static String conflictHtml(final Entity entity, final boolean selected) {
        final StringBuilder html = new StringBuilder("<html><b>").append(escape(entity.toString())).append("</b>");
        final List<String> attributes = entity.getAttributes();
        for(int f=0; f<attributes.size(); ++f) {
            if(!entity.hasConflict(f)) {
                continue;
            }
            final StringJoiner values = new StringJoiner(" ≠ ");
            for(final StatedValue value : entity.getValues(f)) {
                values.add(escape(value.toString()));
            }
            for(final Entity target : entity.getReferences(f)) {
                values.add("→ " + escape(target.getLabel()));
            }
            html.append("<br>").append(selected ? "" : "<font color=\"#be0000\">")
                .append(escape(attributes.get(f))).append(": ").append(values)
                .append(selected ? "" : "</font>");
        }
        return html.append("</html>").toString();
    }

    private void onSelectionChanged() {
        final List<Entity> selection = canvas.getSelectedEntities();
        btMerge.setEnabled(selection.size() >= 2);
        btSeparate.setEnabled(selection.size()==1 && selection.get(0).getMembers().size()>1);
        if(selection.size()!=1 || selection.get(0)!=lConflicts.getSelectedValue()) {
            lConflicts.clearSelection(); //so clicking the conflict again shows it again
        }
        epDetails.setText(details(selection));
        epDetails.setCaretPosition(0);
        final ChangeEvent event = new ChangeEvent(this);
        for(final ChangeListener listener : selectionListeners) {
            listener.stateChanged(event);
        }
    }

    /**
     * Opens the evidence of the entity; if several state it, lists them at
     * x, y to choose one.
     */
    private void openEvidence(final Entity entity, final Component invoker, final int x, final int y) {
        if(entity.getMembers().size() == 1) {
            evidenceOpener.accept(entity.getMembers().get(0).getKey());
            return;
        }
        final JPopupMenu menu = new JPopupMenu();
        for(final Member member : entity.getMembers()) {
            if(menu.getComponentCount() == MAX_MENU_ITEMS) {
                menu.add("… all " + entity.getMembers().size() + " are listed below the graph").setEnabled(false);
                break;
            }
            final JMenuItem item = new JMenuItem(member.getEvidence() + ":  "
                    + Describer.summary(project.getSchema(), member.getInstance()));
            item.addActionListener(e -> evidenceOpener.accept(member.getKey()));
            menu.add(item);
        }
        menu.show(invoker, x, y);
    }



    private void mergeSelected() {
        final List<Entity> selection = canvas.getSelectedEntities();
        if(project==null || selection.size()<2) {
            return;
        }
        final String type = selection.get(0).getType();
        for(final Entity entity : selection) {
            if(!entity.getType().equals(type)) {
                JOptionPane.showMessageDialog(this,
                        "Only entities of the same type can be merged.",
                        "Merge", JOptionPane.WARNING_MESSAGE);
                return;
            }
        }

        final Set<InstanceKey> keys = new LinkedHashSet<>();
        for(final Entity entity : selection) {
            for(final Member member : entity.getMembers()) {
                keys.add(member.getKey());
            }
        }
        //earlier "distinct" between them are overruled
        final List<Decision> overruled = new ArrayList<>();
        for(final Decision decision : project.getDecisions()) {
            if(decision.getKind()==Decision.Kind.DISTINCT
                    && keys.contains(decision.getFirst())
                    && keys.contains(decision.getSecond())) {
                overruled.add(decision);
            }
        }
        decide(overruled, same(keys));
    }

    /**
     * @return decisions that all the objects are the same: not only one of
     *         each entity merged, the others may fit nothing anymore once
     *         the entities conflict
     */
    static List<Decision> same(final Collection<InstanceKey> keys) {
        final List<Decision> same = new ArrayList<>();
        InstanceKey first = null;
        for(final InstanceKey key : keys) {
            if(first == null) {
                first = key;
            } else {
                same.add(new Decision(Decision.Kind.SAME, first, key));
            }
        }
        return same;
    }

    /**
     * @param apart objects of the entity that aren't the same as its others
     * @param earlier the decisions so far
     * @return the decisions to add
     */
    static List<Decision> separate(final Entity entity, final Set<InstanceKey> apart,
                                   final Collection<Decision> earlier) {
        final Set<InstanceKey> others = new LinkedHashSet<>();
        for(final Member member : entity.getMembers()) {
            if(!apart.contains(member.getKey())) {
                others.add(member.getKey());
            }
        }
        final List<Decision> result = new ArrayList<>();
        for(final InstanceKey key : apart) {
            for(final InstanceKey other : others) {
                result.add(new Decision(Decision.Kind.DISTINCT, key, other));
            }
        }
        //the others may have been declared the same only by way of those now apart
        for(final Decision decision : earlier) {
            if(decision.getKind()==Decision.Kind.SAME
                    && (apart.contains(decision.getFirst()) && others.contains(decision.getSecond())
                        || others.contains(decision.getFirst()) && apart.contains(decision.getSecond()))) {
                result.addAll(same(others));
                break;
            }
        }
        return result;
    }

    private void decide(final List<Decision> withdrawn, final List<Decision> added) {
        try {
            project.decide(withdrawn, added);
        } catch(final SQLException ex) {
            JOptionPane.showMessageDialog(this, SqlExceptions.describe(ex),
                    "Storing the decision failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void separateSelected() {
        final List<Entity> selection = canvas.getSelectedEntities();
        if(project==null || selection.size()!=1) {
            return;
        }
        final Entity entity = selection.get(0);
        final Confirmed<Set<InstanceKey>> apart =
                SeparatePanel.showDialog(this, project.getSchema(), entity);
        if(apart.isPresent()) {
            decide(Collections.<Decision>emptyList(),
                    separate(entity, apart.get(), project.getDecisions()));
        }
    }



    private static String link(final String href, final String text) {
        return "<a href=\"" + escape(href) + "\">" + escape(text) + "</a>";
    }

    private static String keyLink(final String kind, final InstanceKey key, final String text) {
        return link(kind + ":" + key.getEvidenceId() + "|" + key.getInstanceId(), text);
    }

    private void onLink(final String href) {
        final int colon = href.indexOf(':'), bar = href.lastIndexOf('|');
        if(colon<0 || bar<colon) {
            return;
        }
        final InstanceKey key;
        try {
            key = new InstanceKey(href.substring(colon+1, bar),
                    Integer.parseInt(href.substring(bar+1)));
        } catch(final NumberFormatException ex) {
            return;
        }
        if(href.startsWith("entity:")) {
            final Entity entity = graph.getEntity(key);
            if(entity != null) {
                canvas.reveal(entity);
            }
        } else if(href.startsWith("evidence:")) {
            evidenceOpener.accept(key);
        }
    }

    /** @return the member of the entity stated in the evidence */
    private static InstanceKey memberIn(final Entity entity, final Evidence evidence) {
        for(final Member member : entity.getMembers()) {
            if(member.getEvidence() == evidence) {
                return member.getKey();
            }
        }
        return entity.getKey();
    }

    private static String stating(final Entity entity, final List<Evidence> evidence) {
        final StringBuilder html = new StringBuilder(" <font color=\"#777777\">(");
        for(int i=0; i<evidence.size(); ++i) {
            if(i > 0) {
                html.append(", ");
            }
            html.append(keyLink("evidence", memberIn(entity, evidence.get(i)),
                    evidence.get(i).toString()));
        }
        return html.append(")</font>").toString();
    }

    private String details(final List<Entity> selection) {
        final StringBuilder html = new StringBuilder("<html><body>");
        if(selection.size() > 1) {
            html.append("<b>").append(selection.size()).append(" entities selected</b><ul>");
            for(final Entity entity : selection) {
                html.append("<li>").append(keyLink("entity", entity.getKey(), entity.toString()));
            }
            html.append("</ul>");
        } else if(selection.size() == 1) {
            final Entity entity = selection.get(0);
            final List<String> attributes = entity.getAttributes();
            html.append("<b>").append(escape(entity.getType())).append("</b>")
                .append(" &ndash; merged from ")
                .append(count(entity.getMembers().size(), "object", "objects"))
                .append(" in ").append(entity.getEvidence().size()).append(" evidence");
            if(entity.hasConflict()) {
                html.append(" &ndash; <font color=\"#be0000\">the evidence conflicts</font>");
            }
            html.append("<table cellspacing=\"0\" cellpadding=\"2\">");
            for(int f=0; f<attributes.size(); ++f) {
                final boolean conflict = entity.hasConflict(f);
                html.append("<tr><td valign=\"top\"><b>").append(escape(attributes.get(f)))
                    .append("</b></td><td>");
                final List<StatedValue> values = entity.getValues(f);
                final List<Entity> targets = entity.getReferences(f);
                if(values.isEmpty() && targets.isEmpty()) {
                    html.append("<font color=\"#999999\">unknown</font>");
                }
                for(int i=0; i<values.size(); ++i) {
                    if(i > 0) {
                        html.append("<br>");
                    }
                    final StatedValue value = values.get(i);
                    html.append(conflict ? "<font color=\"#be0000\">" : "")
                        .append(escape(value.toString()))
                        .append(conflict ? "</font>" : "")
                        .append(stating(entity, value.getEvidence()));
                }
                for(int i=0; i<targets.size(); ++i) {
                    if(i>0 || !values.isEmpty()) {
                        html.append("<br>");
                    }
                    html.append("&rarr; ").append(keyLink("entity", targets.get(i).getKey(),
                            targets.get(i).toString()))
                        .append(stating(entity, entity.getReferenceEvidence(f, targets.get(i))));
                }
                html.append("</td></tr>");
            }
            html.append("</table>");

            final StringBuilder incoming = new StringBuilder();
            for(final Entity other : graph.getEntities()) {
                final List<String> otherAttributes = other.getAttributes();
                for(int f=0; f<otherAttributes.size(); ++f) {
                    if(other.getReferences(f).contains(entity)) {
                        incoming.append("<li>").append(keyLink("entity", other.getKey(), other.toString()))
                                .append(" <font color=\"#777777\">(").append(escape(otherAttributes.get(f)))
                                .append(")</font>");
                    }
                }
            }
            if(incoming.length() > 0) {
                html.append("<b>Referenced by</b><ul>").append(incoming).append("</ul>");
            }

            html.append("<b>Objects</b><ul>");
            for(final Member member : entity.getMembers()) {
                html.append("<li>").append(keyLink("evidence", member.getKey(), member.getEvidence().toString()))
                    .append(": ").append(escape(Describer.summary(
                            project.getSchema(), member.getInstance())));
            }
            html.append("</ul>");
        }
        return html.append("</body></html>").toString();
    }
}
