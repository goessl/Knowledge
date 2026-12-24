package knowledge;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.HyperlinkEvent;



/**
 * All explanations, kept out of the way: one help page opened with the Help
 * menu, a "?" button or F1, at the topic of where it was opened.
 */
public final class Help {
    private Help() { }

    /** Sections of the help page. */
    public enum Topic {
        CONTENTS("contents"), ADDING("adding"), DESCRIBING("describing"), INK("ink"),
        DECISIONS("decisions"), SCHEMA("schema");

        private final String anchor;

        Topic(final String anchor) {
            this.anchor = anchor;
        }

        /** @return the name of its section in the help page */
        public String getAnchor() {
            return anchor;
        }
    }

    public static final KeyStroke KEY = KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0);

    private static JDialog dialog = null;
    private static JEditorPane page = null;



    /** @return the help page as HTML */
    static String text() {
        try(final InputStream in = Help.class.getResourceAsStream("help.html")) {
            if(in == null) {
                return "<html><body>The help is missing.</body></html>";
            }
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buffer = new byte[8192];
            for(int n; (n = in.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch(final IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /**
     * Shows the help beside the window of the component, which stays usable.
     *
     * @param parent where help was asked for
     */
    public static void show(final Component parent, final Topic topic) {
        final Window owner = parent instanceof Window ? (Window)parent : SwingUtilities.getWindowAncestor(parent);
        if(dialog==null || dialog.getOwner()!=owner || !dialog.isDisplayable()) {
            if(dialog != null) {
                dialog.dispose();
            }
            page = new JEditorPane("text/html", text());
            page.setEditable(false);
            page.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
            page.addHyperlinkListener(e -> {
                if(e.getEventType()==HyperlinkEvent.EventType.ACTIVATED
                        && e.getDescription()!=null && e.getDescription().startsWith("#")) {
                    page.scrollToReference(e.getDescription().substring(1));
                }
            });
            dialog = new JDialog(owner, "Help");
            dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            dialog.add(new JScrollPane(page));
            dialog.setSize(new Dimension(620, 640));
            dialog.setLocationRelativeTo(owner);
            dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                    KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        }
        dialog.setVisible(true);
        dialog.toFront();
        final JEditorPane shown = page;
        SwingUtilities.invokeLater(() -> shown.scrollToReference(topic.getAnchor()));
    }

    /** @return a small "?" button showing the topic */
    public static JButton button(final Topic topic) {
        final JButton button = new JButton("?");
        button.setToolTipText("Help (F1)");
        button.setMargin(new Insets(1, 6, 1, 6));
        button.addActionListener(e -> show(button, topic));
        return button;
    }

    /** F1 anywhere in the window of the component shows the topic. */
    public static void install(final JComponent component, final Topic topic) {
        component.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KEY, "help");
        component.getActionMap().put("help", new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                show(component, topic);
            }
        });
    }

    /**
     * Puts a "?" button over the top right corner of the content, e.g. into
     * the free space beside tabs, and installs F1.
     *
     * @return the content with the button
     */
    public static JComponent corner(final JComponent content, final Topic topic) {
        final JPanel panel = new JPanel(new GridBagLayout()) {
            @Override
            public boolean isOptimizedDrawingEnabled() {
                return false; //the button overlaps the content
            }
        };
        final GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.weighty = 1;
        c.anchor = GridBagConstraints.NORTHEAST;
        c.insets = new Insets(1, 0, 0, 2);
        panel.add(button(topic), c); //first: painted on top
        c.fill = GridBagConstraints.BOTH;
        c.insets = new Insets(0, 0, 0, 0);
        panel.add(content, c);
        install(panel, topic);
        return panel;
    }
}
