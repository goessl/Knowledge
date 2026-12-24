package genealogy;

import genealogy.ahnentafel.IntListMap;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

public class TestNonNegativeIntegerNonNullMap {
    public static void main(final String[] args) {
        final IntListMap<String> people = new IntListMap<>();
        people.put(3, "Anna");
        people.put(1, "Berta");
        people.put(4, "Carl");
        people.put(2, "Dora");
        people.put(5, "Emil");
        
        
        final JFrame frame = new JFrame("ListModelMap");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        
        final JTabbedPane pMain = new JTabbedPane();
        pMain.addTab("Dense", new JList<>(people));
        pMain.addTab("Sparse", new JList<>(new SparseModel<>(people)));
        frame.add(pMain, BorderLayout.CENTER);
        
        final JPanel controls = new JPanel(new GridLayout(0, 1));
        final JButton putButton = new JButton("Put");
        putButton.addActionListener((final ActionEvent e) -> {
            final Integer key = showKeyDialog(putButton);
            if(key != null) {
                final String person = JOptionPane.showInputDialog(putButton, "Person:", people.get(key));
                if(person != null) {
                    people.put(key, person);
                }
            }
        });
        controls.add(putButton);
        final JButton removeButton = new JButton("Remove");
        removeButton.addActionListener((final ActionEvent e) -> {
            final Integer key = showKeyDialog(removeButton);
            if(key != null) {
                people.remove(key);
            }
        });
        controls.add(removeButton);
        final JButton removeValueButton = new JButton("Remove value");
        removeValueButton.addActionListener((final ActionEvent e) -> {
            final String person = JOptionPane.showInputDialog(removeValueButton, "Person:");
            if(person != null) {
                people.values().remove(person);
            }
        });
        controls.add(removeValueButton);
        final JButton clearButton = new JButton("Clear");
        clearButton.addActionListener((final ActionEvent e) -> {
            people.clear();
        });
        controls.add(clearButton);
        frame.add(controls, BorderLayout.SOUTH);
        
        frame.pack();
        frame.setVisible(true);
    }
    
    private static Integer showKeyDialog(final JButton parent) {
        final String key = JOptionPane.showInputDialog(parent, "Key:");
        if(key == null) {
            return null;
        }
        
        try {
            return Integer.valueOf(key.trim());
        } catch(final NumberFormatException ex) {
            JOptionPane.showMessageDialog(parent, ex.getMessage(), "NumberFormatException", JOptionPane.ERROR_MESSAGE);
            return null;
        }
    }
}
