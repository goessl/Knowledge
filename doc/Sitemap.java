// Draws doc/sitemap.png: opens every window, dialog and menu of Knowledge on a
// demo database, captures them and lays them out. Not part of the build.
//
// Build Knowledge, then from the project folder (screen unlocked, mouse still):
//   mkdir build\sitemap
//   javac -encoding UTF-8 -d build\sitemap -cp "dist\Knowledge.jar;dist\lib\*" doc\Sitemap.java
//   java -cp "build\sitemap;dist\Knowledge.jar;dist\lib\*" Sitemap build\sitemap doc\sitemap.png
import betterswing.blobs.ImmutableFileBlob;
import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
import knowledge.Help;
import knowledge.KnowledgeFrame;
import knowledge.Project;
import knowledge.db.ConnectionSettings;
import knowledge.db.DatabaseWizard;
import knowledge.evidence.*;
import knowledge.graph.Decision;
import knowledge.graph.Entity;
import knowledge.graph.GraphPanel;
import knowledge.graph.GraphPreview;
import knowledge.graph.InstanceKey;
import knowledge.graph.KnowledgeGraph;
import knowledge.matricula.MatriculaOnline;
import knowledge.schema.Schema;

/**
 * Opens every frame, dialog and menu of Knowledge, captures them and lays
 * them out as one sitemap image: sections by where they are reached from.
 */
public class Sitemap {

    static File dir, out, scans;
    static KnowledgeFrame frame;

    // ---- what was captured

    static final class Shot {
        final String section, id, title, how;
        final File file;
        Shot(String section, String id, String title, String how, File file) {
            this.section = section; this.id = id; this.title = title; this.how = how; this.file = file;
        }
    }

    static final List<Shot> shots = new ArrayList<>();
    static final List<String> failures = new ArrayList<>();
    static String section = "";
    static char sectionLetter = '@';
    static int number = 0;

    static void section(String name) {
        section = name;
        ++sectionLetter;
        number = 0;
        System.out.println("== " + name);
    }

    /** captures the screen there as the next shot of the section */
    static void capture(Rectangle bounds, String title, String how) throws Exception {
        Thread.sleep(700);
        String id = "" + sectionLetter + (++number);
        File file = new File(dir, id + ".png");
        ImageIO.write(new Robot().createScreenCapture(bounds), "png", file);
        shots.add(new Shot(section, id, title, how, file));
        System.out.println("  " + id + " " + title + " " + bounds.width + "x" + bounds.height);
    }

    static Rectangle screen(Component c) throws Exception {
        final Rectangle[] r = new Rectangle[1];
        edt(() -> r[0] = new Rectangle(c.getLocationOnScreen(), c.getSize()));
        return r[0];
    }

    static Rectangle union(Component... cs) throws Exception {
        Rectangle r = null;
        for (Component c : cs) r = r == null ? screen(c) : r.union(screen(c));
        r.grow(6, 6);
        return r.intersection(new Rectangle(Toolkit.getDefaultToolkit().getScreenSize()));
    }

    interface Step { void run() throws Exception; }

    /** dialogs that stay open for the next steps */
    static final Set<Window> kept = Collections.newSetFromMap(new IdentityHashMap<>());

    /** runs a step, noting a failure instead of stopping, and closes what it opened */
    static void step(String what, Step step) {
        Set<Window> before = Collections.emptySet();
        try {
            before = showing();
            step.run();
        } catch (Throwable t) {
            failures.add(what + ": " + t);
            System.out.println("  FAILED " + what + ": " + t);
            t.printStackTrace(System.out);
        }
        try {
            edt(() -> MenuSelectionManager.defaultManager().clearSelectedPath());
            closeDialogs(before);
        } catch (Exception ex) {
            System.out.println("  cleanup: " + ex);
        }
    }

    /** closes the kept dialogs too */
    static void release() {
        kept.clear();
        try {
            closeDialogs(Collections.emptySet());
        } catch (Exception ex) {
            System.out.println("  cleanup: " + ex);
        }
    }

    // ---- Swing helpers

    static Object field(Object o, Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    interface ThrowingRunnable { void run() throws Exception; }

    static void edt(ThrowingRunnable r) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try { r.run(); } catch (Exception ex) { throw new RuntimeException(ex); }
        });
    }

    static void later(Object target, Class<?> type, String method, Class<?>[] types, Object... args) throws Exception {
        Method m = type.getDeclaredMethod(method, types);
        m.setAccessible(true);
        SwingUtilities.invokeLater(() -> {
            try { m.invoke(target, args); } catch (Exception ex) { ex.printStackTrace(); }
        });
    }

    static void later(String method, Class<?>[] types, Object... args) throws Exception {
        later(frame, KnowledgeFrame.class, method, types, args);
    }

    static <T extends Component> List<T> all(Container root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) found.add(type.cast(c));
            if (c instanceof Container) found.addAll(all((Container) c, type));
        }
        return found;
    }

    static Set<Window> showing() throws Exception {
        Set<Window> result = Collections.newSetFromMap(new IdentityHashMap<>());
        edt(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof JDialog) result.add(w); });
        return result;
    }

    /** waits for a dialog that wasn't showing before */
    static JDialog newDialog(Set<Window> before) throws Exception {
        for (int i = 0; i < 80; ++i) {
            final JDialog[] found = new JDialog[1];
            edt(() -> {
                for (Window w : Window.getWindows())
                    if (w instanceof JDialog && w.isShowing() && !before.contains(w)) found[0] = (JDialog) w;
            });
            if (found[0] != null) { Thread.sleep(500); return found[0]; }
            Thread.sleep(100);
        }
        throw new IllegalStateException("no new dialog");
    }

    /** opens a dialog later on the event thread and waits for it */
    static JDialog open(ThrowingRunnable opener) throws Exception {
        Set<Window> before = showing();
        SwingUtilities.invokeLater(() -> { try { opener.run(); } catch (Exception ex) { ex.printStackTrace(); } });
        return newDialog(before);
    }

    static JDialog click(Container root, String text) throws Exception {
        return open(button(root, text)::doClick);
    }

    static AbstractButton button(Container root, String text) throws Exception {
        final AbstractButton[] found = new AbstractButton[1];
        edt(() -> { for (AbstractButton b : all(root, AbstractButton.class)) if (text.equals(b.getText()) && b.isShowing()) found[0] = b; });
        if (found[0] == null) throw new IllegalStateException("no button " + text);
        return found[0];
    }

    static boolean hasButton(Container root, String text) throws Exception {
        try { button(root, text); return true; } catch (IllegalStateException none) { return false; }
    }

    /** closes the dialog with Cancel, No or Close, else disposes it */
    static void close(JDialog d) throws Exception {
        for (String text : new String[]{"Cancel", "No", "Close"}) {
            if (hasButton(d.getRootPane(), text)) {
                AbstractButton b = button(d.getRootPane(), text);
                SwingUtilities.invokeLater(b::doClick);
                waitGone(d);
                return;
            }
        }
        edt(d::dispose);
        waitGone(d);
    }

    /** closes the dialogs opened since, but the kept, the newest first; "discard?" questions are answered with Yes */
    static void closeDialogs(Set<Window> before) throws Exception {
        for (int round = 0; round < 12; ++round) {
            final List<JDialog> open = new ArrayList<>();
            edt(() -> { for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isShowing() && !before.contains(w)) open.add((JDialog) w); });
            JDialog top = open.isEmpty() ? null : open.get(open.size() - 1);
            if (top == null || (kept.contains(top) && open.stream().allMatch(kept::contains))) return;
            if (kept.contains(top)) { for (JDialog d : open) if (!kept.contains(d)) top = d; }
            if (hasButton(top.getRootPane(), "Yes") && hasButton(top.getRootPane(), "No")
                    && top.getTitle() != null && !top.getTitle().startsWith("Remove")) {
                AbstractButton yes = button(top.getRootPane(), "Yes");
                SwingUtilities.invokeLater(yes::doClick);
                Thread.sleep(400);
            } else {
                close(top);
            }
        }
    }

    static void waitGone(JDialog d) throws Exception {
        for (int i = 0; i < 50; ++i) {
            final boolean[] showing = new boolean[1];
            edt(() -> showing[0] = d.isShowing());
            if (!showing[0]) return;
            Thread.sleep(100);
        }
        throw new IllegalStateException("still showing: " + d.getTitle());
    }

    static JPopupMenu popup() throws Exception {
        for (int i = 0; i < 30; ++i) {
            final JPopupMenu[] found = new JPopupMenu[1];
            edt(() -> {
                for (Window w : Window.getWindows()) {
                    if (w.isShowing() && w instanceof RootPaneContainer)
                        for (JPopupMenu p : all(((RootPaneContainer) w).getLayeredPane(), JPopupMenu.class)) if (p.isShowing()) found[0] = p;
                    if (w.isShowing() && w instanceof JWindow)
                        for (JPopupMenu p : all(((JWindow) w).getContentPane(), JPopupMenu.class)) if (p.isShowing()) found[0] = p;
                }
            });
            if (found[0] != null) { Thread.sleep(300); return found[0]; }
            Thread.sleep(100);
        }
        throw new IllegalStateException("no popup");
    }

    static void choose(JPopupMenu menu, String text) throws Exception {
        final JMenuItem[] item = new JMenuItem[1];
        edt(() -> { for (MenuElement e : menu.getSubElements()) if (e instanceof JMenuItem && ((JMenuItem) e).getText().equals(text)) item[0] = (JMenuItem) e; });
        if (item[0] == null) throw new IllegalStateException("no item " + text);
        SwingUtilities.invokeLater(item[0]::doClick);
        Thread.sleep(400);
    }

    static void rightClick(JComponent c, int x, int y) throws Exception {
        edt(() -> {
            long now = System.currentTimeMillis();
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON3_DOWN_MASK, x, y, 1, true, MouseEvent.BUTTON3));
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, now + 50, 0, x, y, 1, true, MouseEvent.BUTTON3));
        });
    }

    /** shows the demo files in a file chooser instead of the user's */
    static void showScans(JDialog d) throws Exception {
        edt(() -> all(d.getContentPane(), JFileChooser.class).get(0).setCurrentDirectory(scans));
    }

    // ---- demo data

    static ImmutableFileBlob image(String name, String... lines) throws Exception {
        BufferedImage img = new BufferedImage(700, 900, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xf0, 0xe6, 0xcc));
        g.fillRect(0, 0, 700, 900);
        g.setColor(new Color(0x40, 0x30, 0x20));
        g.setFont(new Font(Font.SERIF, Font.ITALIC, 34));
        for (int i = 0; i < lines.length; ++i) g.drawString(lines[i], 50, 120 + 60 * i);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bytes);
        return new ImmutableFileBlob(name, bytes.toByteArray());
    }

    /** @return evidence as a scan of the Matricula Online page */
    static Evidence matricula(Evidence evidence, String page) {
        return evidence.withType(MatriculaOnline.EVIDENCE_TYPE, Collections.singletonMap(MatriculaOnline.URL_ATTRIBUTE,
                "https://data.matricula-online.eu/…/?pg=" + page));
    }

    static Map<String, Object> values(Object... pairs) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) values.put((String) pairs[i], pairs[i + 1]);
        return values;
    }

    // ---- the tour

    public static void main(String[] args) {
        try {
            tour(args);
        } catch (Throwable ex) { //else its windows would stay
            ex.printStackTrace();
            System.exit(1);
        }
    }

    static void tour(String[] args) throws Exception {
        Thread watchdog = new Thread(() -> { try { Thread.sleep(400000); } catch (InterruptedException e) { } System.out.println("WATCHDOG"); System.exit(2); });
        watchdog.setDaemon(true);
        watchdog.start();
        dir = new File(args[0], "run-" + System.currentTimeMillis());
        out = new File(args[1]);
        scans = new File(dir, "Scans");
        scans.mkdirs();
        for (String name : new String[]{"Taufe 1820.png", "Taufe 1822.png", "Tod 1890.png", "Trauung 1845.png"})
            Files.write(new File(scans, name).toPath(), image(name, name).getData());
        String url = "jdbc:hsqldb:mem:demo";

        for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
            if ("Nimbus".equals(info.getName())) UIManager.setLookAndFeel(info.getClassName());
        }
        ToolTipManager.sharedInstance().setEnabled(false);
        edt(() -> {
            JFrame backdrop = new JFrame(); //hides the desktop, dialogs are captured with what's around them
            backdrop.setUndecorated(true);
            backdrop.getContentPane().setBackground(new Color(0xd8d8d6));
            backdrop.setBounds(new Rectangle(Toolkit.getDefaultToolkit().getScreenSize()));
            backdrop.setVisible(true);
            frame = new KnowledgeFrame();
            frame.setSize(1300, 820);
            frame.setLocation(10, 10);
            frame.setVisible(true);
            Method open = KnowledgeFrame.class.getDeclaredMethod("open", ConnectionSettings.class);
            open.setAccessible(true);
            open.invoke(frame, new ConnectionSettings(url, "SA", ""));
        });
        Project project = (Project) field(frame, KnowledgeFrame.class, "project");
        Schema genealogy = Schema.parseText(new String(
                Files.readAllBytes(Paths.get("schemas/Genealogy.schema")), StandardCharsets.UTF_8));
        edt(() -> {
            project.rewrite(genealogy, project.getEvidence());
            Evidence a = project.addEvidence(matricula(new Evidence(image("Taufe 1820.png", "Taufbuch St. Andrä", "Seite 12",
                    "Paul Huber, Sohn der Anna", "geb. 2. Jänner 1820", "Religion: rk")), "12")
                    .withSnippet(new Snippet(Arrays.asList(
                            new Instance(1, "Person", values("forename", "Paul", "surname", "Huber", "religion", "rk",
                                    "birth", new Reference(2), "mother", new Reference(4))),
                            new Instance(2, "Event", values("timestamp", LocalDate.of(1820, 1, 2), "location", new Reference(3))),
                            new Instance(3, "Location", values("name", "St. Andrä")),
                            new Instance(4, "Person", values("forename", "Anna", "surname", "Huber"))))));
            Evidence b = project.addEvidence(matricula(new Evidence(image("Trauung 1845.png", "Trauungsbuch", "Seite 13",
                    "Paul Huber, Weber", "Religion: rk", "∞ Theresia Moser", "am 12. Mai 1845")), "13")
                    .withSnippet(new Snippet(Arrays.asList(
                            new Instance(1, "Person", values("forename", "Paul", "surname", "Huber", "religion", "rk",
                                    "occupation", new Reference(2))),
                            new Instance(2, "Occupation", values("title", "Weber")),
                            new Instance(3, "Marriage", values("event", new Reference(4),
                                    "groom", new Reference(1), "bride", new Reference(5))),
                            new Instance(4, "Event", values("timestamp", LocalDate.of(1845, 5, 12))),
                            new Instance(5, "Person", values("forename", "Theresia", "surname", "Moser"))))));
            Evidence c = project.addEvidence(matricula(new Evidence(image("Tod 1890.png", "Sterbebuch", "Seite 40",
                    "Paul Huber, Weber, ev.")), "40")
                    .withSnippet(new Snippet(Arrays.asList(
                            new Instance(1, "Person", values("forename", "Paul", "surname", "Huber", "religion", "ev"))))));
            project.addEvidence(new Evidence(image("Firmung 1832.png", "Firmbuch")));
            project.decide(Arrays.asList(
                    new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1)),
                    new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 1), new InstanceKey(c.getId(), 1))));
        });
        Thread.sleep(2500);
        GraphPanel graph = (GraphPanel) field(frame, KnowledgeFrame.class, "pGraph");
        JComponent canvas = (JComponent) field(graph, GraphPanel.class, "canvas");
        JList<?> list = (JList<?>) field(frame, KnowledgeFrame.class, "lEvidenceList");
        final Entity[] paul = new Entity[1];
        edt(() -> {
            KnowledgeGraph g = (KnowledgeGraph) field(graph, GraphPanel.class, "graph");
            for (Entity e : g.getEntities()) if (e.getMembers().size() >= 3) paul[0] = e;
        });

        // ---------------------------------------------------------------
        section("Startup");
        step("database", () -> {
            JDialog d = open(() -> DatabaseWizard.showDialog(null));
            capture(screen(d), d.getTitle(), "At startup, before the main window: open or create a database");
            edt(button(d.getRootPane(), "Create new")::doClick);
            capture(screen(d), "Create new", "Create new in it");
            close(d);
        });

        // ---------------------------------------------------------------
        section("Main window");
        step("main", () -> {
            edt(() -> {
                Method select = canvas.getClass().getDeclaredMethod("reveal", Entity.class);
                select.setAccessible(true);
                select.invoke(canvas, paul[0]);
                list.setSelectedIndex(0);
            });
            Thread.sleep(800);
            capture(screen(frame), "Main window",
                    "Evidence list with ＋ ˄ ✎ 👁 ˅ －, graph with Fit · Re-layout · Merge selected · Separate… "
                    + "and how many entities have conflicts; details of the selected entity below. Merge selected has no dialog.");
        });
        step("search", () -> {
            JTextField search = (JTextField) field(frame, KnowledgeFrame.class, "tfSearch");
            edt(() -> {
                search.requestFocusInWindow();
                search.setText("Person Huber");
            });
            Thread.sleep(600);
            later("revealMatch", new Class<?>[]{int.class}, 1);
            Thread.sleep(800);
            capture(screen(frame), "Search",
                    "Ctrl+F: the evidence list shows only what's found, the graph fades the rest; "
                    + "Enter / Shift+Enter: next / previous entity found, Esc: clear");
            edt(() -> search.setText(""));
            Thread.sleep(600);
        });
        JMenuBar bar = frame.getJMenuBar();
        for (int i = 0; i < 4; ++i) { //File, Knowledge, Review, Help
            final int m = i;
            step("menu " + i, () -> {
                JMenu menu = bar.getMenu(m);
                edt(menu::doClick);
                Thread.sleep(400);
                capture(union(menu, menu.getPopupMenu()), menu.getText() + " menu", "Menu bar");
            });
        }
        step("filter", () -> {
            JComboBox<?> filter = (JComboBox<?>) field(frame, KnowledgeFrame.class, "cbEvidenceFilter");
            edt(filter::showPopup);
            JPopupMenu p = popup();
            capture(union(filter, p), "Evidence filter", "Combo box above the evidence list");
            edt(filter::hidePopup);
        });
        step("conflicts", () -> {
            JMenuItem conflicts = (JMenuItem) field(frame, KnowledgeFrame.class, "miConflicts");
            edt(conflicts::doClick);
            Thread.sleep(600);
            capture(screen(graph), "Conflicts", "Review › " + conflicts.getText() + ": lists entities whose evidence conflicts beside the graph");
            edt(conflicts::doClick);
        });
        step("double click", () -> {
            later(graph, GraphPanel.class, "openEvidence", new Class<?>[]{Entity.class, Component.class, int.class, int.class},
                    paul[0], canvas, 320, 220);
            JPopupMenu choice = popup();
            Rectangle r = union(choice);
            r.grow(80, 60);
            capture(r, "Which evidence?", "Double-click an entity of several evidence (of one evidence: opens it directly)");
        });
        step("separate", () -> {
            edt(() -> {
                KnowledgeGraph g = (KnowledgeGraph) field(graph, GraphPanel.class, "graph");
                for (Entity e : g.getEntities()) if (e.getMembers().size() >= 3) paul[0] = e;
                Method select = canvas.getClass().getDeclaredMethod("reveal", Entity.class);
                select.setAccessible(true);
                select.invoke(canvas, paul[0]);
            });
            Thread.sleep(500);
            System.out.println("  separate enabled: " + button(graph, "Separate…").isEnabled());
            JDialog d = click(graph, "Separate…");
            capture(screen(d), d.getTitle(), "Select an entity, Separate… in the graph toolbar");
        });
        step("remove", () -> {
            edt(() -> list.setSelectedIndex(3));
            AbstractButton remove = button(frame.getContentPane(), "－");
            JDialog d = open(remove::doClick);
            capture(screen(d), d.getTitle(), "－ beside the evidence list, or Delete");
            close(d);
        });
        step("help", () -> {
            JDialog d = open(() -> Help.show(frame, Help.Topic.CONTENTS));
            capture(screen(d), "Help", "Help › Help, F1, or ? in dialogs (opens at their topic)");
            edt(d::dispose);
        });

        // ---------------------------------------------------------------
        section("File menu");
        step("matricula", () -> {
            JMenuItem item = (JMenuItem) field(frame, KnowledgeFrame.class, "miMatricula");
            JDialog d = open(item::doClick);
            capture(screen(d), d.getTitle(), "File › Add from Matricula Online…; then downloads the scan and opens New evidence");
        });

        // ---------------------------------------------------------------
        section("＋ Add evidence");
        step("file chooser", () -> {
            AbstractButton add = button(frame.getContentPane(), "＋");
            JDialog d = open(add::doClick);
            showScans(d);
            capture(screen(d), "Choose images", "＋ beside the evidence list (system file chooser; 📂 in Name and type opens it too)");
        });
        final JDialog[] adding = new JDialog[1];
        step("new evidence", () -> {
            Set<Window> before = showing();
            later("addEvidence", new Class<?>[]{List.class}, Collections.singletonList(
                    new Evidence(image("Taufe 1822.png", "Taufbuch St. Andrä", "Seite 15", "Maria Huber", "geb. 8. Mai 1822"))));
            JDialog first = newDialog(before);
            before.add(first);
            JDialog second = newDialog(before);
            JDialog info = first.getTitle().startsWith("Name and type") ? first : second;
            JDialog big = info == first ? second : first;
            adding[0] = big;
            kept.add(big);
            capture(screen(big), "New evidence + Name and type", "Chosen images one after another; name and type are asked first, over the image");
            NameAndTypePanel nt = all(info.getContentPane(), NameAndTypePanel.class).get(0);
            Evidence shown = (Evidence) field(nt, NameAndTypePanel.class, "initial");
            edt(() -> nt.set(matricula(shown, "15")));
            Thread.sleep(500);
            capture(screen(info), "Name and type", "Type MatriculaOnline chosen: its attributes appear");
            Thread.sleep(300);
            AbstractButton ok = button(info.getRootPane(), "OK");
            SwingUtilities.invokeLater(ok::doClick);
            waitGone(info);
        });
        if (adding[0] != null) {
            JDialog big = adding[0];
            EvidencePanel ep = all(big.getContentPane(), EvidencePanel.class).get(0);
            SnippetPanel sp = (SnippetPanel) field(ep, EvidencePanel.class, "pSnippet");
            step("type menu", () -> {
                AbstractButton add = button(sp, "＋");
                SwingUtilities.invokeLater(add::doClick);
                JPopupMenu types = popup();
                capture(union(big, types), "Object types", "＋ beside the objects of the evidence");
                Set<Window> before = showing();
                choose(types, "Other type…");
                JDialog d = newDialog(before);
                capture(screen(d), d.getTitle() + ": other type", "Object types › Other type…");
                close(d);
            });
            step("object", () -> {
                AbstractButton add = button(sp, "＋");
                SwingUtilities.invokeLater(add::doClick);
                choose(popup(), "Person");
                Thread.sleep(500);
                edt(() -> {
                    JPanel pForm = (JPanel) field(sp, SnippetPanel.class, "pForm");
                    all(pForm, JTextField.class).get(0).setText("Maria");
                });
                Thread.sleep(500);
                capture(screen(big), "New evidence", "After name and type: image, objects, their form and a preview of what they say");
            });
            step("add attribute", () -> {
                JDialog d = click(sp, "＋ Attribute…");
                capture(screen(d), d.getTitle(), "＋ Attribute… below an object's form");
                close(d);
            });
            step("change type", () -> {
                JPanel pForm = (JPanel) field(sp, SnippetPanel.class, "pForm");
                AbstractButton pen = null;
                for (AbstractButton b : all(pForm, AbstractButton.class)) if ("✎".equals(b.getText()) && b.isShowing()) { pen = b; break; }
                SwingUtilities.invokeLater(pen::doClick);
                capture(union(big, popup()), "Change type", "✎ beside an object's type");
            });
            step("reference", () -> {
                JPanel pForm = (JPanel) field(sp, SnippetPanel.class, "pForm");
                JComboBox<?> combo = null;
                for (JComboBox<?> c : all(pForm, JComboBox.class)) if (c.isShowing()) { combo = c; break; }
                final JComboBox<?> cb = combo;
                edt(cb::showPopup);
                JPopupMenu p = popup();
                Rectangle r = union(cb, p);
                r.grow(120, 40);
                capture(r, "Reference", "Combo of a → attribute: objects of the type; ＋ beside it adds a new one, → goes to it");
                edt(cb::hidePopup);
            });
            step("preview menu", () -> {
                GraphPreview preview = all(big.getContentPane(), GraphPreview.class).get(0);
                JComponent pc = (JComponent) field(preview, GraphPreview.class, "canvas");
                rightClick(pc, 30, 30);
                JPopupMenu p = popup();
                Rectangle r = union(p);
                r.grow(120, 60);
                capture(r, "Preview menu", "Right click into the preview of the evidence dialog");
            });
            step("maximise", () -> {
                AbstractButton max = (AbstractButton) field(ep, EvidencePanel.class, "btMaximise");
                edt(max::doClick);
                Thread.sleep(500);
                capture(screen(big), "Maximised", "🗖 over the image (🗗 restores)");
                edt(max::doClick);
            });
            step("save", () -> {
                AbstractButton save = (AbstractButton) field(ep, EvidencePanel.class, "btSave");
                JDialog d = open(save::doClick);
                showScans(d);
                capture(screen(d), "Save image", "💾 over the image (system file chooser)");
                close(d);
            });
            step("discard", () -> {
                JDialog d = click(big.getRootPane(), "Cancel");
                capture(screen(d), d.getTitle(), "Cancel in an evidence dialog with changes");
            });
        }
        release();

        // ---------------------------------------------------------------
        section("✎ Edit evidence");
        final JDialog[] editing = new JDialog[1];
        step("edit", () -> {
            JDialog d = open(() -> {
                Method m = KnowledgeFrame.class.getDeclaredMethod("editEvidence", int.class, int.class);
                m.setAccessible(true);
                m.invoke(frame, 0, -1);
            });
            editing[0] = d;
            kept.add(d);
            capture(screen(d), "Edit evidence", "✎ beside the evidence list, or double-click evidence");
        });
        if (editing[0] != null) {
            JDialog edit = editing[0];
            EvidencePanel ep = all(edit.getContentPane(), EvidencePanel.class).get(0);
            step("correct", () -> {
                AbstractButton info = (AbstractButton) field(ep, EvidencePanel.class, "btInfo");
                JDialog d = open(info::doClick);
                capture(screen(d), "Correct name and type", "✎ beside the evidence's name in the dialog");
                JTextField name = all(d.getContentPane(), JTextField.class).get(0);
                edt(() -> name.setText("Taufe 1820 Paul.png"));
                JDialog confirm = click(d.getRootPane(), "OK");
                capture(screen(confirm), "Confirm correction", "OK with changes: correcting needs the tick");
            });

            // -----------------------------------------------------------
            section("✒ Ink editor");
            step("ink", () -> {
                SnippetPanel sp = all(ep, SnippetPanel.class).get(0);
                AbstractButton ink = (AbstractButton) ((Map<?, ?>) field(sp, SnippetPanel.class, "inkButtons")).get("forename");
                JDialog editor = open(ink::doClick);
                Set<Window> before = showing();
                later(editor, editor.getClass(), "detect", new Class<?>[]{Rectangle.class}, new Rectangle(40, 200, 80, 55));
                JDialog detect = newDialog(before);
                capture(screen(detect), "Detect ink", "Rectangle or Lasso in the ink editor, then drag around the writing");
                SwingUtilities.invokeLater(button(detect.getRootPane(), "OK")::doClick);
                waitGone(detect);
                capture(screen(editor), "Ink editor", "✒ beside a value in an evidence dialog: its ink is red");
                JDialog verify = click(editor.getRootPane(), "Verify");
                capture(screen(verify), verify.getTitle(), "Verify in the ink editor");
                close(verify);
                edt(button(editor.getRootPane(), "Undo")::doClick); //nothing to discard then
                close(editor);
            });
        }
        release();

        // ---------------------------------------------------------------
        section("👁 View evidence");
        final JDialog[] viewing = new JDialog[1];
        step("view", () -> {
            edt(() -> list.setSelectedIndex(0));
            AbstractButton view = button(frame.getContentPane(), "👁");
            JDialog d = open(view::doClick);
            viewing[0] = d;
            kept.add(d);
            capture(screen(d), "View evidence", "👁 beside the evidence list: nothing can be changed");
        });
        if (viewing[0] != null) {
            EvidencePanel ep = all(viewing[0].getContentPane(), EvidencePanel.class).get(0);
            step("view info", () -> {
                AbstractButton info = (AbstractButton) field(ep, EvidencePanel.class, "btInfo");
                JDialog d = open(info::doClick);
                capture(screen(d), "Name and type", "👁 beside the evidence's name in the dialog");
            });
        }
        release();

        // ---------------------------------------------------------------
        section("Knowledge › Edit schema");
        final JDialog[] schema = new JDialog[1];
        step("schema", () -> {
            JMenuItem item = (JMenuItem) field(frame, KnowledgeFrame.class, "miSchema");
            JDialog d = open(item::doClick);
            schema[0] = d;
            kept.add(d);
            capture(screen(d), "Edit schema: object types", "Knowledge › Edit schema…");
        });
        if (schema[0] != null) {
            JDialog d = schema[0];
            JTabbedPane tabs = all(d.getContentPane(), JTabbedPane.class).get(0);
            step("new type", () -> {
                JDialog ask = click(tabs.getSelectedComponent() instanceof Container ? (Container) tabs.getSelectedComponent() : d, "＋");
                capture(screen(ask), ask.getTitle(), "＋ below the types");
                close(ask);
            });
            step("from usage", () -> {
                JDialog ask = click(d.getRootPane(), "Add what objects use");
                capture(screen(ask), ask.getTitle(), "Add what objects use: the types and attributes evidence uses that the schema lacks");
                close(ask);
            });
            step("evidence types", () -> {
                edt(() -> tabs.setSelectedIndex(1));
                Thread.sleep(500);
                capture(screen(d), "Edit schema: evidence types", "Tab Evidence types");
            });
        }
        release();

        // ---------------------------------------------------------------
        section("Knowledge › Manual decisions");
        step("decisions", () -> {
            JMenuItem item = (JMenuItem) field(frame, KnowledgeFrame.class, "miDecisions");
            JDialog d = open(item::doClick);
            capture(screen(d), d.getTitle(), "Knowledge › Manual decisions…: merges and separations, to take back");
        });

        edt(project::close);
        System.out.println("failures: " + failures.size());
        for (String f : failures) System.out.println("  " + f);
        compose();
        System.exit(0);
    }

    // ---- the sitemap image

    static final int WIDTH = 3400, MARGIN = 40, GAP = 34, MAX_H = 520, MAX_W = 1000;
    static final Color[] SECTION_COLORS = {
        new Color(0x3b6ea8), new Color(0x6b7f2a), new Color(0x2a7f6f), new Color(0x8a5a2b),
        new Color(0x6a4c93), new Color(0x9b3d5a), new Color(0x4a5560)
    };

    static void compose() throws Exception {
        Font titleFont = new Font(Font.SANS_SERIF, Font.BOLD, 40);
        Font sectionFont = new Font(Font.SANS_SERIF, Font.BOLD, 28);
        Font captionFont = new Font(Font.SANS_SERIF, Font.BOLD, 18);
        Font howFont = new Font(Font.SANS_SERIF, Font.PLAIN, 16);
        BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D sg = scratch.createGraphics();
        FontMetrics cm = sg.getFontMetrics(captionFont), hm = sg.getFontMetrics(howFont);

        // layout: sections of tiles in rows
        final class Tile { Shot shot; BufferedImage img; int x, y, w, h; List<String> how; }
        List<Object[]> sections = new ArrayList<>(); //name, y, tiles
        List<Tile> tiles = new ArrayList<>();
        int y = MARGIN + 110;
        String current = null;
        int x = MARGIN, rowHeight = 0;
        for (Shot shot : shots) {
            if (!shot.section.equals(current)) {
                if (current != null) y += rowHeight + GAP;
                current = shot.section;
                sections.add(new Object[]{current, y});
                y += 56;
                x = MARGIN;
                rowHeight = 0;
            }
            Tile t = new Tile();
            t.shot = shot;
            t.img = ImageIO.read(shot.file);
            double s = Math.min(1, Math.min((double) MAX_H / t.img.getHeight(), (double) MAX_W / t.img.getWidth()));
            t.w = (int) Math.round(t.img.getWidth() * s);
            t.h = (int) Math.round(t.img.getHeight() * s);
            t.how = wrap(shot.how, hm, Math.max(t.w, 300));
            int tileW = Math.max(t.w, 300);
            int tileH = t.h + 12 + cm.getHeight() + t.how.size() * hm.getHeight();
            if (x + tileW > WIDTH - MARGIN && x > MARGIN) {
                y += rowHeight + GAP;
                x = MARGIN;
                rowHeight = 0;
            }
            t.x = x;
            t.y = y;
            x += tileW + GAP;
            rowHeight = Math.max(rowHeight, tileH);
            tiles.add(t);
        }
        int height = y + rowHeight + MARGIN;

        BufferedImage img = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setColor(new Color(0xf4f4f2));
        g.fillRect(0, 0, WIDTH, height);
        g.setColor(new Color(0x222222));
        g.setFont(titleFont);
        g.drawString("Knowledge — every window, dialog and menu", MARGIN, MARGIN + 40);
        g.setFont(howFont.deriveFont(20f));
        g.setColor(new Color(0x555555));
        g.drawString("Grouped by where they are reached from; under each: how to get there. "
                + "Error messages and the warnings of schema changes are left out. Ids (A1, B2, …) to refer to them.", MARGIN, MARGIN + 80);

        Map<String, Color> colors = new HashMap<>();
        for (int i = 0; i < sections.size(); ++i) {
            String name = (String) sections.get(i)[0];
            int sy = (Integer) sections.get(i)[1];
            Color color = SECTION_COLORS[i % SECTION_COLORS.length];
            colors.put(name, color);
            g.setColor(color);
            g.fillRoundRect(MARGIN - 14, sy, WIDTH - 2 * MARGIN + 28, 44, 12, 12);
            g.setColor(Color.WHITE);
            g.setFont(sectionFont);
            g.drawString(name, MARGIN, sy + 32);
        }
        for (Tile t : tiles) {
            Color color = colors.get(t.shot.section);
            g.setColor(new Color(0, 0, 0, 40));
            g.fillRect(t.x + 4, t.y + 4, t.w, t.h);
            g.drawImage(t.img, t.x, t.y, t.w, t.h, null);
            g.setColor(new Color(0x999999));
            g.drawRect(t.x, t.y, t.w - 1, t.h - 1);
            // id badge
            g.setFont(captionFont);
            int bw = g.getFontMetrics().stringWidth(t.shot.id) + 14;
            g.setColor(color);
            g.fillRoundRect(t.x - 8, t.y - 10, bw, 26, 10, 10);
            g.setColor(Color.WHITE);
            g.drawString(t.shot.id, t.x - 1, t.y + 9);
            int ty = t.y + t.h + 10 + cm.getAscent();
            g.setColor(new Color(0x222222));
            g.drawString(t.shot.title, t.x, ty);
            g.setFont(howFont);
            g.setColor(new Color(0x555555));
            ty += cm.getDescent();
            for (String line : t.how) {
                ty += hm.getHeight();
                g.drawString(line, t.x, ty - hm.getDescent());
            }
        }
        g.dispose();
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);
        System.out.println("sitemap " + WIDTH + "x" + height + " with " + tiles.size() + " shots: " + out);
    }

    static List<String> wrap(String text, FontMetrics fm, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && fm.stringWidth(line + " " + word) > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }
}
