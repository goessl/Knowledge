package knowledge.attributes;

import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import betterswing.text.NullableTextField;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;



public class PathPanel extends JPanel implements EditorComponent<String[]> {
    public static final int COLUMN_COUNT = 10;
    
    private boolean editable = true;
    
    
    
    public PathPanel() {
        initComponents();
    }
    
    
    
    public static Confirmed<Attribute>
        showCreateDialog(final Component parent) {
        return EditorDialog.showCreateDialog(parent, "Create attribute",
                new AttributePanel());
    }
    
    public static Confirmed<Attribute>
        showEditDialog(final Component parent, final Attribute initial) {
        return EditorDialog.showEditDialog(parent, "Edit attribute",
                new AttributePanel(), initial);
    }
    
    public static void
        showViewDialog(final Component parent, final Attribute value) {
        EditorDialog.showViewDialog(parent, "View attribute",
                new AttributePanel(), value);
    }
    
    
    
    //enabled/editable state of segments and buttons follows from here
    private void update() {
        for(final Component component : pSegments.getComponents()) {
            component.setEnabled(isEnabled());
            ((NullableTextField)component).setEditable(editable);
        }
        btAdd.setEnabled(isEnabled() && editable);
        btRemove.setEnabled(isEnabled() && editable && !lNullLabel.isVisible());
    }
    
    
    
    @Override
    public void setEditable(final boolean editable) {
        this.editable = editable;
        update();
    }
    
    @Override
    public void setEnabled(final boolean enabled) {
        super.setEnabled(enabled);
        pSegments.setEnabled(enabled);
        pControls.setEnabled(enabled);
        update();
    }
    
    @Override
    public void set(final String[] path) {
        pSegments.removeAll();
        lNullLabel.setVisible(path == null);
        if(path != null) {
            for(final String segment : path) {
                pSegments.add(new NullableTextField(segment, COLUMN_COUNT));
            }
        }
        update();
        revalidate();
        repaint();
    }
    
    @Override
    public String[] get() {
        if(!lNullLabel.isVisible()) {
            final List<String> path = new ArrayList<>();
            for(final Component component : pSegments.getComponents()) {
                path.add(((NullableTextField)component).get());
            }
            return path.toArray(new String[path.size()]);
        } else {
            return null;
        }
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        pSegments = new javax.swing.JPanel();
        pControls = new javax.swing.JPanel();
        btRemove = new javax.swing.JButton();
        btAdd = new javax.swing.JButton();
        lNullLabel = new javax.swing.JLabel();

        setLayout(new java.awt.BorderLayout());

        pSegments.setLayout(new java.awt.GridLayout(1, 0));
        add(pSegments, java.awt.BorderLayout.CENTER);

        pControls.setLayout(new java.awt.GridLayout(1, 0));

        btRemove.setText("－");
        btRemove.setToolTipText("Remove");
        btRemove.setEnabled(false);
        btRemove.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onRemove(evt);
            }
        });
        pControls.add(btRemove);

        btAdd.setText("＋");
        btAdd.setToolTipText("Add");
        btAdd.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onAdd(evt);
            }
        });
        pControls.add(btAdd);

        add(pControls, java.awt.BorderLayout.EAST);

        lNullLabel.setText("<null>");
        lNullLabel.setEnabled(false);
        add(lNullLabel, java.awt.BorderLayout.WEST);
    }// </editor-fold>//GEN-END:initComponents
    
    
    
    private void onRemove(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onRemove
        //also works in illegal state:
        //get()==null && btRemove.isEnabled()
        final int count = pSegments.getComponentCount();
        if(count == 0) {
            lNullLabel.setVisible(true);
        } else {
            pSegments.remove(count-1);
        }
        update();
        revalidate();
        repaint();
    }//GEN-LAST:event_onRemove
    
    private void onAdd(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onAdd
        if(lNullLabel.isVisible()) {
            lNullLabel.setVisible(false); //null -> empty path
            update();
        } else {
            final NullableTextField tfSegment =
                    new NullableTextField(COLUMN_COUNT);
            pSegments.add(tfSegment);
            update();
            revalidate();
            repaint();
            tfSegment.requestFocusInWindow();
        }
    }//GEN-LAST:event_onAdd
    
    
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btAdd;
    private javax.swing.JButton btRemove;
    private javax.swing.JLabel lNullLabel;
    private javax.swing.JPanel pControls;
    private javax.swing.JPanel pSegments;
    // End of variables declaration//GEN-END:variables
}
