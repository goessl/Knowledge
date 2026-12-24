package knowledge.ink;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;



/**
 * Tool bar like Office's ribbon: large buttons with an icon and a name,
 * side by side in groups with a caption saying what they are for.
 */
final class Ribbon extends JPanel {

    private static final Color BACKGROUND = new Color(0xF5F6F8);
    private static final Color LINE = new Color(0xC8CCD2);
    private static final Color CAPTION = new Color(0x6B7280);
    private static final Color HOVER = new Color(0xDCE8F8);
    private static final Color SELECTED = new Color(0xBCD6F5);
    private static final Color SELECTED_LINE = new Color(0x5B96DA);
    private static final Dimension BUTTON_SIZE = new Dimension(68, 62);

    Ribbon() {
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        setBackground(BACKGROUND);
        setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE));
    }



    /** Adds a group at the right. */
    void addGroup(final String caption, final JComponent... tools) {
        final JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        for(final JComponent tool : tools) {
            row.add(tool);
            row.add(Box.createHorizontalStrut(2));
        }
        final JLabel label = new JLabel(caption, SwingConstants.CENTER);
        label.setForeground(CAPTION);
        label.setFont(label.getFont().deriveFont(label.getFont().getSize2D() - 1));

        final JPanel group = new JPanel(new BorderLayout(0, 1)) {
            @Override
            public Dimension getMaximumSize() { //groups stay side by side at the left
                return new Dimension(getPreferredSize().width, Integer.MAX_VALUE);
            }
        };
        group.setOpaque(false);
        group.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, LINE),
                BorderFactory.createEmptyBorder(4, 5, 3, 5)));
        group.add(row, BorderLayout.CENTER);
        group.add(label, BorderLayout.SOUTH);
        add(group);
    }

    /** @return A button for something done at once. */
    static JButton command(final String name, final Icon icon) {
        final JButton button = new JButton(name, icon) {
            @Override
            protected void paintComponent(final Graphics g) {
                paintGround(this, g);
                super.paintComponent(g);
            }
        };
        layOut(button);
        return button;
    }

    /** @return A button for a tool, staying pressed while it's the one in use. */
    static JToggleButton tool(final String name, final Icon icon) {
        final JToggleButton button = new JToggleButton(name, icon) {
            @Override
            protected void paintComponent(final Graphics g) {
                paintGround(this, g);
                super.paintComponent(g);
            }
        };
        layOut(button);
        return button;
    }

    private static void layOut(final AbstractButton button) {
        button.setVerticalTextPosition(SwingConstants.BOTTOM);
        button.setHorizontalTextPosition(SwingConstants.CENTER);
        button.setIconTextGap(2);
        button.setContentAreaFilled(false);
        button.setBorder(BorderFactory.createEmptyBorder(3, 2, 3, 2));
        button.setRolloverEnabled(true);
        final Dimension size = new Dimension(
                Math.max(BUTTON_SIZE.width, button.getPreferredSize().width + 4), BUTTON_SIZE.height);
        button.setMinimumSize(size);
        button.setPreferredSize(size);
        button.setMaximumSize(size);
        // The focus stays in the image, for the keys of the tools
        button.setFocusable(false);
    }

    /** Flat until the mouse is over it or it's selected. */
    private static void paintGround(final AbstractButton button, final Graphics g) {
        final boolean pressed = button.isSelected() || button.getModel().isArmed() && button.getModel().isPressed();
        if(!button.isEnabled() || !pressed && !button.getModel().isRollover()) {
            return;
        }
        final Graphics2D g2 = (Graphics2D)g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(pressed ? SELECTED : HOVER);
        g2.fillRoundRect(0, 0, button.getWidth() - 1, button.getHeight() - 1, 8, 8);
        if(pressed) {
            g2.setColor(SELECTED_LINE);
            g2.drawRoundRect(0, 0, button.getWidth() - 1, button.getHeight() - 1, 8, 8);
        }
        g2.dispose();
    }

    /** @return A tool tip like Office's: name and key, below what it does. */
    static String toolTip(final String name, final String key, final String description) {
        return "<html><b>" + name + "</b>&nbsp; (" + key + ")<br>" + description + "</html>";
    }
}
