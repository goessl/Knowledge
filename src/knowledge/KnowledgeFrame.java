package knowledge;

import betterswing.blobs.ImmutableFileBlob;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorDialog;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.net.URI;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.AbstractAction;
import javax.swing.Box;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JDialog;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import knowledge.db.ConnectionSettings;
import knowledge.db.DatabaseWizard;
import knowledge.db.KnowledgeDatabase;
import knowledge.evidence.Evidence;
import knowledge.evidence.EvidenceCellRenderer;
import knowledge.evidence.EvidenceFilter;
import knowledge.evidence.EvidencePanel;
import knowledge.evidence.ImageFiles;
import knowledge.graph.Decision;
import knowledge.graph.Entity;
import knowledge.graph.GraphPanel;
import knowledge.graph.InstanceKey;
import knowledge.graph.Member;
import knowledge.matricula.MatriculaOnline;
import knowledge.schema.Schema;
import knowledge.schema.SchemaChange;
import knowledge.schema.SchemaEditor;
import knowledge.schema.SchemaMigration;



/**
 * The main window: the evidence list at the left, the knowledge graph merged
 * from it at the right, the menus and the search above. Opens a database
 * first, chosen with the database wizard or given as arguments.
 */
public class KnowledgeFrame extends JFrame {

    private static final Logger LOGGER = Logger.getLogger(KnowledgeFrame.class.getName());

    private final Project project = new Project();
    private final EvidenceCellRenderer evidenceRenderer = new EvidenceCellRenderer();
    /** The evidence passing the chosen filter and matching the search, what the list shows. */
    private final FilteredListModel<Evidence> shownEvidence = new FilteredListModel<>(project.getEvidence());
    private final DefaultComboBoxModel<EvidenceFilter> evidenceFilters = new DefaultComboBoxModel<>();
    /** what the evidence list shows, to tell whether it changed */
    private EvidenceFilter shownFilter = null;
    private Search shownSearch = null;

    private final JTextField tfSearch = new HintField("Search (Ctrl+F)", 16);
    private final JLabel lSearch = new JLabel();
    /** searches when typing pauses */
    private final Timer searchTimer = new Timer(150, e -> applySearch());
    private Search search = Search.NONE;
    /** The last Matricula Online page downloaded, to go on with the next. */
    private String lastMatriculaPage = "";



    /** A text field showing a hint while it's empty. */
    private static final class HintField extends JTextField {
        private final String hint;

        HintField(final String hint, final int columns) {
            super(columns);
            this.hint = hint;
        }

        @Override
        protected void paintComponent(final Graphics g) {
            super.paintComponent(g);
            if(getText().isEmpty()) {
                final Graphics2D g2 = (Graphics2D)g.create();
                try {
                    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                            RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g2.setColor(Color.GRAY);
                    g2.setFont(getFont());
                    final Insets insets = getInsets();
                    final FontMetrics metrics = g2.getFontMetrics();
                    g2.drawString(hint, insets.left + 2,
                            (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
                } finally {
                    g2.dispose();
                }
            }
        }
    }



    public KnowledgeFrame() {
        initComponents();
        initSearch();

        cbEvidenceFilter.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list,
                    final Object value, final int index,
                    final boolean isSelected, final boolean cellHasFocus) {
                String text = String.valueOf(value);
                if(value instanceof EvidenceFilter) {
                    int count = 0;
                    for(final Evidence evidence : project.getEvidence()) {
                        count += ((EvidenceFilter)value).test(evidence) ? 1 : 0;
                    }
                    text += " (" + count + ")";
                }
                return super.getListCellRendererComponent(list, text, index, isSelected, cellHasFocus);
            }
        });
        cbEvidenceFilter.addActionListener(e -> onEvidenceFilter());
        updateEvidenceFilters();
        project.getEvidence().addListDataListener(new ListDataListener() { //counts
            @Override
            public void intervalAdded(final ListDataEvent e) {
                cbEvidenceFilter.repaint();
            }
            @Override
            public void intervalRemoved(final ListDataEvent e) {
                cbEvidenceFilter.repaint();
            }
            @Override
            public void contentsChanged(final ListDataEvent e) {
                cbEvidenceFilter.repaint();
            }
        });

        evidenceRenderer.setSchema(project.getSchema());
        lEvidenceList.setCellRenderer(evidenceRenderer);
        updateEvidenceButtons();
        //cells of one size, as wide as the list: else the list renders all
        //cells to measure them, and makes thumbnails of all evidence
        lEvidenceList.setFixedCellHeight(evidenceRenderer.getListCellRendererComponent(lEvidenceList,
                EvidenceCellRenderer.PROTOTYPE, 0, false, false).getPreferredSize().height);
        spEvidenceList.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(final ComponentEvent e) {
                lEvidenceList.setFixedCellWidth(spEvidenceList.getViewport().getWidth());
            }
        });
        lEvidenceList.addListSelectionListener(e -> {
            if(!e.getValueIsAdjusting()) {
                onEvidenceSelection();
            }
        });
        lEvidenceList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent e) {
                if(e.getClickCount()==2 && SwingUtilities.isLeftMouseButton(e)) {
                    final int index = lEvidenceList.locationToIndex(e.getPoint());
                    if(index>=0 && lEvidenceList.getCellBounds(index, index).contains(e.getPoint())) {
                        editEvidence(shownEvidence.toSourceIndex(index), -1);
                    }
                }
            }
        });
        lEvidenceList.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "remove");
        lEvidenceList.getActionMap().put("remove", new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                onEvidenceListRemove(e);
            }
        });
        lEvidenceList.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "edit");
        lEvidenceList.getActionMap().put("edit", new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                onEvidenceListEdit(e);
            }
        });

        miHelp.setAccelerator(Help.KEY);
        miConflicts.setToolTipText("Lists the entities whose evidence conflicts beside the graph, to review them");

        pGraph.setChangeListener(() -> {
            updateSearchStatus();
            updateConflicts();
        });
        pGraph.setProject(project);
        pGraph.setEvidenceOpener(this::openEvidence);
        pGraph.addSelectionListener(e -> onGraphSelection());
        project.addPropertyChangeListener(e -> {
            if(Project.DATABASE_PROPERTY.equals(e.getPropertyName())) {
                updateTitle();
            } else if(Project.SCHEMA_PROPERTY.equals(e.getPropertyName())) {
                evidenceRenderer.setSchema(project.getSchema());
                updateEvidenceFilters();
                shownEvidence.refilter(); //required fields may have changed
                lEvidenceList.repaint();
            }
        });

        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(new Dimension(Math.min(1400, screen.width * 9 / 10),
                              Math.min(880, screen.height * 9 / 10)));
        setLocationRelativeTo(null);
        pMain.setResizeWeight(0.2);
        pMain.setDividerLocation(330);
        updateTitle();
    }



    /** The search field at the right of the menu bar. */
    private void initSearch() {
        searchTimer.setRepeats(false);
        tfSearch.setToolTipText("<html>Shows only the evidence and entities with all these words,"
                + "<br>ignoring case and accents. Types count too, e.g. <i>Person Huber</i>."
                + "<br>Enter: next entity, Shift+Enter: previous, Esc: clear</html>");
        tfSearch.setMaximumSize(tfSearch.getPreferredSize());
        tfSearch.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(final DocumentEvent e) {
                searchTimer.restart();
            }
            @Override
            public void removeUpdate(final DocumentEvent e) {
                searchTimer.restart();
            }
            @Override
            public void changedUpdate(final DocumentEvent e) { }
        });
        bind(tfSearch, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "nextMatch", () -> revealMatch(1));
        bind(tfSearch, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK),
                "previousMatch", () -> revealMatch(-1));
        bind(tfSearch, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearSearch", this::clearSearch);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke(KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK), "search");
        getRootPane().getActionMap().put("search", new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                tfSearch.requestFocusInWindow();
                tfSearch.selectAll();
            }
        });
        lSearch.setForeground(Color.DARK_GRAY);
        mbMenuBar.add(Box.createHorizontalGlue());
        mbMenuBar.add(lSearch);
        mbMenuBar.add(Box.createHorizontalStrut(8));
        mbMenuBar.add(tfSearch);
        mbMenuBar.add(Box.createHorizontalStrut(4));
    }

    private static void bind(final JComponent component, final KeyStroke key, final String name,
                             final Runnable action) {
        component.getInputMap().put(key, name);
        component.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                action.run();
            }
        });
    }

    /** Searches what's entered now. */
    private void applySearch() {
        searchTimer.stop();
        final Search entered = Search.of(tfSearch.getText());
        if(!entered.equals(search)) {
            search = entered;
            showEvidence();
            pGraph.setSearch(search);
            updateSearchStatus();
        }
    }

    private void clearSearch() {
        tfSearch.setText("");
        applySearch();
    }

    /** Shows the next (1) or previous (-1) entity found. */
    private void revealMatch(final int step) {
        applySearch(); //typing may not have paused yet
        pGraph.revealMatch(step);
        updateSearchStatus();
    }

    /** e.g. "12 entities · 3 evidence", "entity 2 of 12 · 3 evidence" */
    private void updateSearchStatus() {
        if(search.isEmpty()) {
            lSearch.setText("");
            return;
        }
        int evidence = 0;
        for(int i=0; i<project.getEvidence().getSize(); ++i) {
            evidence += search.matches(project.getEvidence().getElementAt(i)) ? 1 : 0;
        }
        final int entities = pGraph.getMatchCount();
        final int revealed = pGraph.getRevealedMatch();
        lSearch.setText((revealed>0 ? "entity " + revealed + " of " + entities
                         : entities + (entities==1 ? " entity" : " entities"))
                + " · " + evidence + " evidence");
        lSearch.setForeground(entities+evidence == 0 ? new Color(176, 0, 0) : Color.DARK_GRAY);
    }



    /** Says in Review › Conflicts how many entities have conflicting evidence. */
    private void updateConflicts() {
        final int count = pGraph.getConflictCount();
        miConflicts.setText(count==0 ? "Conflicts" : "Conflicts (" + count + ")");
        miConflicts.setForeground(count==0 ? null : GraphPanel.CONFLICT_COLOR);
    }

    private void updateTitle() {
        final KnowledgeDatabase database = project.getDatabase();
        setTitle("Knowledge - " + (database!=null ? database.getName() : "no database"));
    }

    private void showError(final String title, final Exception ex) {
        LOGGER.log(Level.INFO, title, ex);
        final String message = ex instanceof SQLException
                               ? SqlExceptions.describe((SQLException)ex)
                               : ex.getMessage();
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private static JScrollPane textList(final String intro, final List<String> lines) {
        final StringBuilder text = new StringBuilder(intro).append("\n\n");
        for(final String line : lines) {
            text.append("• ").append(line).append('\n');
        }
        final JTextArea area = new JTextArea(text.toString(), Math.min(16, lines.size() + 3), 70);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setCaretPosition(0);
        return new JScrollPane(area);
    }

    private void showWarnings(final List<String> warnings) {
        if(!warnings.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    textList("The schema hasn't got the type of this evidence, it's shown without type:",
                            warnings),
                    "Unknown evidence types", JOptionPane.WARNING_MESSAGE);
        }
    }



    /** Offers the filters of the current schema, keeping the chosen one if it's still there. */
    private void updateEvidenceFilters() {
        final Object chosen = evidenceFilters.getSelectedItem();
        evidenceFilters.removeAllElements();
        evidenceFilters.addElement(EvidenceFilter.all());
        for(final knowledge.schema.Type type : project.getSchema().getEvidenceTypes()) {
            evidenceFilters.addElement(EvidenceFilter.ofType(type.getName()));
        }
        evidenceFilters.addElement(EvidenceFilter.withoutType());
        evidenceFilters.addElement(EvidenceFilter.incomplete(project::getSchema));
        evidenceFilters.setSelectedItem(evidenceFilters.getIndexOf(chosen) >= 0
                ? evidenceFilters.getElementAt(evidenceFilters.getIndexOf(chosen))
                : evidenceFilters.getElementAt(0));
    }

    private EvidenceFilter getEvidenceFilter() {
        final Object chosen = evidenceFilters.getSelectedItem();
        return chosen instanceof EvidenceFilter ? (EvidenceFilter)chosen : EvidenceFilter.all();
    }

    private void onEvidenceFilter() {
        showEvidence();
    }

    /**
     * Shows the evidence passing the chosen filter and matching the search,
     * keeping the selection where possible.
     */
    private void showEvidence() {
        final EvidenceFilter filter = getEvidenceFilter();
        final Search matching = search;
        if(filter.equals(shownFilter) && matching.equals(shownSearch)) {
            return;
        }
        shownFilter = filter;
        shownSearch = matching;
        final List<Evidence> selected = lEvidenceList.getSelectedValuesList();
        shownEvidence.setFilter(evidence -> filter.test(evidence) && matching.matches(evidence));
        final List<Integer> indices = new ArrayList<>();
        for(final Evidence evidence : selected) {
            final int index = shownEvidence.toShownIndex(project.getEvidence().indexOf(evidence));
            if(index >= 0) {
                indices.add(index);
            }
        }
        lEvidenceList.setSelectedIndices(indices.stream().mapToInt(Integer::intValue).toArray());
        updateEvidenceButtons();
    }

    /** The buttons act on the selected evidence: without any they are off. */
    private void updateEvidenceButtons() {
        final boolean selected = !lEvidenceList.isSelectionEmpty();
        final boolean all = showsAll();
        btEvidenceListEdit.setEnabled(selected);
        btEvidenceListView.setEnabled(selected);
        btEvidenceListRemove.setEnabled(selected);
        btEvidenceListUp.setEnabled(selected && all);
        btEvidenceListDown.setEnabled(selected && all);
        final String hidden = "Show all evidence, without search, to reorder it";
        btEvidenceListUp.setToolTipText(all ? "Up" : hidden);
        btEvidenceListDown.setToolTipText(all ? "Down" : hidden);
    }

    /** @return whether the list shows all evidence: only then it can be reordered */
    private boolean showsAll() {
        return getEvidenceFilter().isAll() && search.isEmpty();
    }

    /** @param filter filter to choose, it's shown if the schema offers it */
    private void setEvidenceFilter(final EvidenceFilter filter) {
        if(evidenceFilters.getIndexOf(filter) >= 0) {
            evidenceFilters.setSelectedItem(evidenceFilters.getElementAt(evidenceFilters.getIndexOf(filter)));
        }
    }

    /** @param index project index of the evidence to select, shown if filtered out */
    private void selectEvidence(final int index) {
        if(shownEvidence.toShownIndex(index) < 0) {
            clearSearch();
        }
        if(shownEvidence.toShownIndex(index) < 0) {
            setEvidenceFilter(EvidenceFilter.all());
        }
        final int shown = shownEvidence.toShownIndex(index);
        if(shown >= 0) {
            lEvidenceList.setSelectedIndex(shown);
            lEvidenceList.ensureIndexIsVisible(shown);
        }
    }

    /** @return the project indices of the selected evidence */
    private int[] getSelectedEvidence() {
        return shownEvidence.toSourceIndices(lEvidenceList.getSelectedIndices());
    }

    /** @param indices project indices of the evidence to select, if shown */
    private void setSelectedEvidence(final int[] indices) {
        final List<Integer> shown = new ArrayList<>();
        for(final int index : indices) {
            final int i = shownEvidence.toShownIndex(index);
            if(i >= 0) {
                shown.add(i);
            }
        }
        lEvidenceList.setSelectedIndices(shown.stream().mapToInt(Integer::intValue).toArray());
    }

    /** Moves the selected evidence one up or down, if the list shows all. */
    private void moveEvidence(final boolean up) {
        if(!showsAll()) { //hidden evidence is in between
            return;
        }
        final int[] indices = getSelectedEvidence();
        try {
            project.moveEvidence(indices, up);
        } catch(final SQLException ex) {
            showError("Storing the order failed", ex);
        }
        setSelectedEvidence(indices);
    }

    private void onEvidenceSelection() {
        updateEvidenceButtons();
        final Set<String> ids = new HashSet<>();
        for(final Evidence evidence : lEvidenceList.getSelectedValuesList()) {
            ids.add(evidence.getId());
        }
        pGraph.setHighlightedEvidence(ids);
    }

    private void onGraphSelection() {
        final Set<String> ids = new HashSet<>();
        for(final Entity entity : pGraph.getSelectedEntities()) {
            for(final Member member : entity.getMembers()) {
                ids.add(member.getEvidence().getId());
            }
        }
        evidenceRenderer.setHighlighted(ids);
        lEvidenceList.repaint();
    }

    /**
     * Edits until stored or cancelled: if storing fails, the edit isn't lost.
     *
     * @param index evidence index
     * @param instanceId object to show first, -1 for any
     * @return whether it was stored, else cancelled
     */
    private boolean editEvidence(final int index, final int instanceId) {
        final Evidence stored = project.getEvidence().get(index);
        final EvidencePanel panel = new EvidencePanel(project.getSchema());
        panel.set(stored);
        panel.selectInstance(instanceId);
        while(true) { //the same panel again: it knows what was changed
            final Confirmed<Evidence> edited = EditorDialog.showEditDialog(
                    this, "Edit evidence: " + stored, panel);
            if(edited.isEmpty()) {
                return false;
            }
            try {
                project.setEvidence(index, edited.get(), panel.getIdMapping());
                return true;
            } catch(final SQLException ex) {
                showError("Storing failed", ex);
            }
        }
    }

    private void openEvidence(final InstanceKey key) {
        for(int i=0; i<project.getEvidence().size(); ++i) {
            if(project.getEvidence().get(i).getId().equals(key.getEvidenceId())) {
                final int shown = shownEvidence.toShownIndex(i);
                if(shown >= 0) { //a filtered out one isn't selected, the filter stays
                    lEvidenceList.setSelectedIndex(shown);
                    lEvidenceList.ensureIndexIsVisible(shown);
                }
                editEvidence(i, key.getInstanceId());
                return;
            }
        }
    }

    /**
     * Adds new evidence, one dialog each: name and type are entered
     * completely first, they're hard to change later; then its objects, or
     * later. Cancelling stops adding.
     */
    private void addEvidence(final List<Evidence> added) {
        for(int i=0; i<added.size(); ++i) {
            final String title = "New evidence" + (added.size()>1 ? " " + (i+1) + " of " + added.size() : "")
                    + ": " + added.get(i);
            Evidence shown = added.get(i);
            while(true) {
                final Confirmed<Evidence> entered = EvidencePanel.showCreateDialog(this,
                        project.getSchema(), shown, title);
                if(entered.isEmpty()) {
                    return;
                }
                try {
                    project.addEvidence(entered.get());
                    selectEvidence(project.getEvidence().size() - 1);
                    break;
                } catch(final SQLException ex) {
                    showError("Storing failed", ex);
                    shown = entered.get();
                }
            }
        }
    }



    /**
     * Connects the database and shows its content, before the frame shows.
     *
     * @return whether it's open now, else the user was told why
     */
    private boolean open(final ConnectionSettings settings) {
        final String failed = "Opening " + settings.getUrl() + " failed";
        final KnowledgeDatabase database;
        final List<String> warnings;
        try {
            database = KnowledgeDatabase.connect(settings);
        } catch(final SQLException | RuntimeException ex) {
            showError(failed, ex);
            return false;
        }
        try {
            warnings = project.open(database);
        } catch(final SQLException | RuntimeException ex) {
            try {
                database.close();
            } catch(final SQLException closeEx) {
                ex.addSuppressed(closeEx);
            }
            showError(failed, ex);
            return false;
        }
        showWarnings(warnings);
        return true;
    }

    /**
     * Asks for a database with the wizard until one opens, before the frame
     * shows.
     *
     * @return whether one was opened, false if cancelled
     */
    private boolean chooseDatabase() {
        while(true) {
            //a window of its own, in the task bar
            final Confirmed<ConnectionSettings> settings = DatabaseWizard.showDialog(null);
            if(settings.isEmpty()) {
                return false;
            }
            if(open(settings.get())) {
                return true;
            }
        }
    }



    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        pMain = new javax.swing.JSplitPane();
        pEvidenceList = new javax.swing.JPanel();
        cbEvidenceFilter = new javax.swing.JComboBox<>();
        spEvidenceList = new javax.swing.JScrollPane();
        lEvidenceList = new javax.swing.JList<>();
        pEvidenceListControls = new javax.swing.JPanel();
        btEvidenceListAdd = new javax.swing.JButton();
        btEvidenceListUp = new javax.swing.JButton();
        btEvidenceListEdit = new javax.swing.JButton();
        btEvidenceListView = new javax.swing.JButton();
        btEvidenceListDown = new javax.swing.JButton();
        btEvidenceListRemove = new javax.swing.JButton();
        pGraph = new knowledge.graph.GraphPanel();
        mbMenuBar = new javax.swing.JMenuBar();
        mFile = new javax.swing.JMenu();
        miMatricula = new javax.swing.JMenuItem();
        mKnowledge = new javax.swing.JMenu();
        miSchema = new javax.swing.JMenuItem();
        miDecisions = new javax.swing.JMenuItem();
        mReview = new javax.swing.JMenu();
        miConflicts = new javax.swing.JCheckBoxMenuItem();
        mHelp = new javax.swing.JMenu();
        miHelp = new javax.swing.JMenuItem();

        setDefaultCloseOperation(javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosing(java.awt.event.WindowEvent evt) {
                onWindowClosing(evt);
            }
        });

        pEvidenceList.setLayout(new java.awt.BorderLayout());

        cbEvidenceFilter.setModel(evidenceFilters);
        cbEvidenceFilter.setToolTipText("Which evidence to show");
        pEvidenceList.add(cbEvidenceFilter, java.awt.BorderLayout.NORTH);

        lEvidenceList.setModel(shownEvidence);
        spEvidenceList.setViewportView(lEvidenceList);

        pEvidenceList.add(spEvidenceList, java.awt.BorderLayout.CENTER);

        pEvidenceListControls.setLayout(new java.awt.GridLayout(0, 1));

        btEvidenceListAdd.setText("＋");
        btEvidenceListAdd.setToolTipText("Add");
        btEvidenceListAdd.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListAdd(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListAdd);

        btEvidenceListUp.setText("˄");
        btEvidenceListUp.setToolTipText("Up");
        btEvidenceListUp.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListUp(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListUp);

        btEvidenceListEdit.setText("✎");
        btEvidenceListEdit.setToolTipText("Edit");
        btEvidenceListEdit.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListEdit(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListEdit);

        btEvidenceListView.setText("👁");
        btEvidenceListView.setToolTipText("View");
        btEvidenceListView.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListView(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListView);

        btEvidenceListDown.setText("˅");
        btEvidenceListDown.setToolTipText("Down");
        btEvidenceListDown.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListDown(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListDown);

        btEvidenceListRemove.setText("－");
        btEvidenceListRemove.setToolTipText("Remove");
        btEvidenceListRemove.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListRemove(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListRemove);

        pEvidenceList.add(pEvidenceListControls, java.awt.BorderLayout.EAST);

        pMain.setLeftComponent(pEvidenceList);
        pMain.setRightComponent(pGraph);

        getContentPane().add(pMain, java.awt.BorderLayout.CENTER);

        mFile.setText("File");

        miMatricula.setText("Add from Matricula Online…");
        miMatricula.setToolTipText("Downloads the scan shown on a Matricula Online page as new evidence");
        miMatricula.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMatricula(evt);
            }
        });
        mFile.add(miMatricula);

        mbMenuBar.add(mFile);

        mKnowledge.setText("Knowledge");

        miSchema.setText("Edit schema…");
        miSchema.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onSchema(evt);
            }
        });
        mKnowledge.add(miSchema);

        miDecisions.setText("Manual decisions…");
        miDecisions.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onDecisions(evt);
            }
        });
        mKnowledge.add(miDecisions);

        mbMenuBar.add(mKnowledge);

        mReview.setText("Review");

        miConflicts.setText("Conflicts");
        miConflicts.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onConflicts(evt);
            }
        });
        mReview.add(miConflicts);

        mbMenuBar.add(mReview);

        mHelp.setText("Help");

        miHelp.setText("Help");
        miHelp.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onHelp(evt);
            }
        });
        mHelp.add(miHelp);

        mbMenuBar.add(mHelp);

        setJMenuBar(mbMenuBar);

        pack();
    }// </editor-fold>//GEN-END:initComponents



    private void onEvidenceListAdd(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListAdd
        final List<Evidence> added = new ArrayList<>();
        for(final ImmutableFileBlob image : ImageFiles.chooseImages(this, true)) {
            added.add(new Evidence(image));
        }
        addEvidence(added);
    }//GEN-LAST:event_onEvidenceListAdd

    private void onHelp(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onHelp
        Help.show(this, Help.Topic.CONTENTS);
    }//GEN-LAST:event_onHelp

    private void onEvidenceListUp(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListUp
        moveEvidence(true);
    }//GEN-LAST:event_onEvidenceListUp

    private void onEvidenceListEdit(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListEdit
        for(final int i : getSelectedEvidence()) {
            if(!editEvidence(i, -1)) {
                break; //cancelling stops editing them
            }
        }
    }//GEN-LAST:event_onEvidenceListEdit

    private void onEvidenceListView(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListView
        for(final Evidence evidence : lEvidenceList.getSelectedValuesList()) {
            EvidencePanel.showViewDialog(this, project.getSchema(), evidence);
        }
    }//GEN-LAST:event_onEvidenceListView

    private void onEvidenceListDown(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListDown
        moveEvidence(false);
    }//GEN-LAST:event_onEvidenceListDown

    private void onEvidenceListRemove(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListRemove
        final int[] indices = getSelectedEvidence();
        if(indices.length == 0) {
            return;
        }
        boolean described = false;
        for(final int i : indices) {
            described |= !project.getEvidence().get(i).getSnippet().isEmpty();
        }
        if(JOptionPane.showConfirmDialog(this,
                "Remove " + (indices.length==1 ? project.getEvidence().get(indices[0]).toString()
                                               : indices.length + " evidence")
                + (described ? " with the knowledge deduced from it" : "")
                + " from the database? This can't be undone.",
                "Remove evidence", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            project.removeEvidence(indices);
        } catch(final SQLException ex) {
            showError("Removing failed", ex);
        }
    }//GEN-LAST:event_onEvidenceListRemove




    private void onMatricula(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onMatricula
        final String title = "Add from Matricula Online";
        final String problem = MatriculaOnline.problem(project.getSchema());
        if(problem != null) { //checked first: the page's address is to be kept
            JOptionPane.showMessageDialog(this, problem, title, JOptionPane.WARNING_MESSAGE);
            return;
        }
        URI page = null;
        String text = lastMatriculaPage;
        while(page == null) {
            text = (String)JOptionPane.showInputDialog(this, "Address of a Matricula Online page showing a scan, e.g.\n"
                    + MatriculaOnline.EXAMPLE, title, JOptionPane.PLAIN_MESSAGE, null, null, text);
            if(text == null) {
                return;
            }
            try {
                page = MatriculaOnline.parsePage(text);
            } catch(final IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), title, JOptionPane.ERROR_MESSAGE);
            }
        }
        lastMatriculaPage = page.toString();
        final ImmutableFileBlob scan = downloadMatricula(page, title);
        if(scan == null) {
            return;
        }
        final Schema schema = MatriculaOnline.withEvidenceType(project.getSchema());
        if(schema != project.getSchema()) {
            try {
                project.setSchema(schema);
            } catch(final SQLException ex) {
                showError("Adding the evidence type " + MatriculaOnline.EVIDENCE_TYPE + " failed", ex);
                return;
            }
        }
        addEvidence(Collections.singletonList(MatriculaOnline.evidence(scan, page)));
    }//GEN-LAST:event_onMatricula

    /**
     * Downloads in the background while a dialog lets the user cancel.
     *
     * @return the scan, null if cancelled or failed: the user was told why
     */
    private ImmutableFileBlob downloadMatricula(final URI page, final String title) {
        final JProgressBar progress = new JProgressBar();
        progress.setIndeterminate(true);
        final JOptionPane pane = new JOptionPane(new Object[]{"Downloading " + page + " …", progress},
                JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION, null, new Object[]{"Cancel"});
        final JDialog dialog = pane.createDialog(this, title);
        final SwingWorker<ImmutableFileBlob, Void> worker = new SwingWorker<ImmutableFileBlob, Void>() {
            @Override
            protected ImmutableFileBlob doInBackground() throws IOException {
                return MatriculaOnline.download(page);
            }

            @Override
            protected void done() {
                dialog.dispose();
            }
        };
        worker.execute();
        dialog.setVisible(true); //until downloaded or cancelled
        if(!worker.isDone()) {
            worker.cancel(true);
            return null;
        }
        try {
            return worker.get();
        } catch(final ExecutionException ex) {
            showError("Downloading failed", ex.getCause() instanceof Exception ? (Exception)ex.getCause() : ex);
        } catch(final InterruptedException | CancellationException ex) {
            //cancelled
        }
        return null;
    }

    private void onWindowClosing(java.awt.event.WindowEvent evt) {//GEN-FIRST:event_onWindowClosing
        try {
            project.close(); //shuts an in-process database down
        } catch(final SQLException ex) {
            showError("Closing the database failed", ex);
        }
        dispose();
        System.exit(0);
    }//GEN-LAST:event_onWindowClosing



    private void onSchema(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onSchema
        final SchemaEditor editor = new SchemaEditor(project.getSchema(), project.getEvidence());
        while(true) { //the same editor again: it knows what was renamed
            final Confirmed<SchemaChange> edited = EditorDialog.showEditDialog(this, "Edit schema", editor);
            if(edited.isEmpty() || edited.get().changesNothing(project.getSchema())) {
                return;
            }
            final SchemaChange change = edited.get();
            final List<Evidence> renamed = change.rename(project.getEvidence());
            final List<String> renames = change.describe(project.getEvidence());
            final List<String> problems = SchemaMigration.check(change.getSchema(), renamed);
            if(!renames.isEmpty() || !problems.isEmpty()) {
                final StringBuilder intro = new StringBuilder();
                if(!renames.isEmpty()) {
                    intro.append("Renamed in the evidence too:");
                    if(!problems.isEmpty()) {
                        renames.forEach(line -> intro.append("\n• ").append(line));
                        intro.append("\n\n");
                    }
                }
                if(!problems.isEmpty()) {
                    intro.append("This evidence would lose its type:");
                }
                final Object[] options = {"Apply", "Edit schema", "Cancel"};
                final int answer = JOptionPane.showOptionDialog(this,
                        textList(intro.toString(), problems.isEmpty() ? renames : problems),
                        "Schema change", JOptionPane.YES_NO_CANCEL_OPTION,
                        problems.isEmpty() ? JOptionPane.QUESTION_MESSAGE : JOptionPane.WARNING_MESSAGE,
                        null, options, options[problems.isEmpty() ? 0 : 1]);
                if(answer == 1) {
                    continue;
                } else if(answer != 0) {
                    return;
                }
            }
            try {
                project.rewrite(change.getSchema(), SchemaMigration.apply(change.getSchema(), renamed));
            } catch(final SQLException ex) {
                showError("Storing the schema failed", ex); //edit again or cancel
                continue;
            }
            final List<String> incomplete = SchemaMigration.incomplete(change.getSchema(), project.getEvidence());
            if(!incomplete.isEmpty() && JOptionPane.showConfirmDialog(this,
                    textList("This evidence misses attributes that are required now. Show it?",
                            incomplete),
                    "Missing attributes", JOptionPane.YES_NO_OPTION,
                    JOptionPane.INFORMATION_MESSAGE) == JOptionPane.YES_OPTION) {
                setEvidenceFilter(EvidenceFilter.incomplete(project::getSchema));
            }
            return;
        }
    }//GEN-LAST:event_onSchema

    private void onDecisions(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onDecisions
        final Confirmed<List<Decision>> decisions = DecisionsPanel.showEditDialog(this, project);
        if(decisions.isPresent()) {
            try {
                project.setDecisions(decisions.get());
            } catch(final SQLException ex) {
                showError("Storing the decisions failed", ex);
            }
        }
    }//GEN-LAST:event_onDecisions

    private void onConflicts(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onConflicts
        pGraph.setConflictsShown(miConflicts.isSelected());
    }//GEN-LAST:event_onConflicts




    /**
     * @param args optionally a JDBC URL to open, user name and password,
     *        else the database wizard asks
     */
    public static void main(final String[] args) {
        try { //Nimbus if there, else the default look and feel
            for(final UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch(final ReflectiveOperationException | UnsupportedLookAndFeelException ex) {
            LOGGER.log(Level.WARNING, "Nimbus look and feel failed", ex);
        }

        SwingUtilities.invokeLater(() -> {
            final KnowledgeFrame frame = new KnowledgeFrame();
            final boolean opened = args.length>0 && frame.open(new ConnectionSettings(args[0],
                    args.length>1 ? args[1] : "SA", args.length>2 ? args[2] : ""))
                    || frame.chooseDatabase();
            if(opened) {
                frame.setVisible(true);
            } else { //nothing to work on
                frame.dispose();
                System.exit(0);
            }
        });
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btEvidenceListAdd;
    private javax.swing.JButton btEvidenceListDown;
    private javax.swing.JButton btEvidenceListEdit;
    private javax.swing.JButton btEvidenceListRemove;
    private javax.swing.JButton btEvidenceListUp;
    private javax.swing.JButton btEvidenceListView;
    private javax.swing.JComboBox<EvidenceFilter> cbEvidenceFilter;
    private javax.swing.JList<Evidence> lEvidenceList;
    private javax.swing.JMenu mFile;
    private javax.swing.JMenu mHelp;
    private javax.swing.JMenu mKnowledge;
    private javax.swing.JMenu mReview;
    private javax.swing.JMenuBar mbMenuBar;
    private javax.swing.JCheckBoxMenuItem miConflicts;
    private javax.swing.JMenuItem miDecisions;
    private javax.swing.JMenuItem miHelp;
    private javax.swing.JMenuItem miMatricula;
    private javax.swing.JMenuItem miSchema;
    private javax.swing.JPanel pEvidenceList;
    private javax.swing.JPanel pEvidenceListControls;
    private knowledge.graph.GraphPanel pGraph;
    private javax.swing.JSplitPane pMain;
    private javax.swing.JScrollPane spEvidenceList;
    // End of variables declaration//GEN-END:variables
}
