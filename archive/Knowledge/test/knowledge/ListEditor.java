package knowledge;

import betterswing.collections.ArrayListModel;
import betterswing.collections.ListModifications;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.swing.JPanel;



public abstract class ListEditor<E>
        extends JPanel implements EditorComponent<List<E>> {
    
    private final ArrayListModel<E> list = new ArrayListModel<>();
    
    
    
    public ListEditor() {
        initComponents();
    }
    
    
    
    public abstract Optional<Confirmed<E>> showCreateDialog(Component parent);
    public abstract Optional<Confirmed<E>> showEditDialog(Component parent, E element);
    public abstract Optional<Confirmed<E>> showViewDialog(Component parent, E element);
    
    
    
    @Override
    public void setEnabled(final boolean enabled) {
        super.setEnabled(enabled);
        
        spList.setEnabled(enabled);
        lList.setEnabled(enabled);
        
        pControls.setEnabled(enabled);
        btAdd.setEnabled(enabled);
        btEdit.setEnabled(enabled);
        btMoveUp.setEnabled(enabled);
        btMoveDown.setEnabled(enabled);
        btRemove.setEnabled(enabled);
    }
    
    @Override
    public void setEditable(final boolean editable) {
        btAdd.setEnabled(editable);
        btEdit.setEnabled(editable);
        btMoveUp.setEnabled(editable);
        btMoveDown.setEnabled(editable);
        btRemove.setEnabled(editable);
    }
    
    @Override
    public void set(final List<E> element) {
        list.clear();
        if(element != null) {
            list.addAll(element);
        }
    }
    
    @Override
    public List<E> get() {
        return new ArrayList<>(list);
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        spList = new javax.swing.JScrollPane();
        lList = new javax.swing.JList<>();
        pControls = new javax.swing.JPanel();
        btAdd = new javax.swing.JButton();
        btMoveUp = new javax.swing.JButton();
        btEdit = new javax.swing.JButton();
        btView = new javax.swing.JButton();
        btMoveDown = new javax.swing.JButton();
        btRemove = new javax.swing.JButton();

        setLayout(new java.awt.BorderLayout());

        lList.setModel(list);
        spList.setViewportView(lList);

        add(spList, java.awt.BorderLayout.CENTER);

        pControls.setLayout(new java.awt.GridLayout(0, 1));

        btAdd.setText("＋");
        btAdd.setToolTipText("Add");
        btAdd.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btAddonAdd(evt);
            }
        });
        pControls.add(btAdd);

        btMoveUp.setText("˄");
        btMoveUp.setToolTipText("Move up");
        btMoveUp.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btMoveUponMoveUp(evt);
            }
        });
        pControls.add(btMoveUp);

        btEdit.setText("✎");
        btEdit.setToolTipText("Edit");
        btEdit.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btEditonEdit(evt);
            }
        });
        pControls.add(btEdit);

        btView.setText("👁");
        btView.setToolTipText("View");
        btView.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onView(evt);
            }
        });
        pControls.add(btView);

        btMoveDown.setText("˅");
        btMoveDown.setToolTipText("Move down");
        btMoveDown.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btMoveDownonMoveDown(evt);
            }
        });
        pControls.add(btMoveDown);

        btRemove.setText("－");
        btRemove.setToolTipText("Remove");
        btRemove.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btRemoveonRemove(evt);
            }
        });
        pControls.add(btRemove);

        add(pControls, java.awt.BorderLayout.EAST);
    }// </editor-fold>//GEN-END:initComponents
    
    
    
    private void btAddonAdd(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btAddonAdd
        final Optional<Confirmed<E>> input = showCreateDialog(this);
        if(input.isPresent()) {
            list.add(input.get().get());
        }
    }//GEN-LAST:event_btAddonAdd
    
    private void btEditonEdit(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btEditonEdit
        final int[] indices = lList.getSelectedIndices();
        for(final int i : indices) {
            final Optional<Confirmed<E>> input = showEditDialog(this, list.get(i));
            if(input.isPresent()) {
                list.set(i, input.get().get());
            }
        }
    }//GEN-LAST:event_btEditonEdit
    
    private void btMoveUponMoveUp(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btMoveUponMoveUp
        final int[] indices = lList.getSelectedIndices();
        ListModifications.moveDown(list, indices);
        lList.setSelectedIndices(indices);
    }//GEN-LAST:event_btMoveUponMoveUp
    
    private void btMoveDownonMoveDown(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btMoveDownonMoveDown
        final int[] indices = lList.getSelectedIndices();
        ListModifications.moveUp(list, indices);
        lList.setSelectedIndices(indices);
    }//GEN-LAST:event_btMoveDownonMoveDown
    
    private void btRemoveonRemove(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btRemoveonRemove
        ListModifications.remove(list, lList.getSelectedIndices());
    }//GEN-LAST:event_btRemoveonRemove
    
    private void onView(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onView
        final int[] indices = lList.getSelectedIndices();
        for(final int i : indices) {
            showViewDialog(this, list.get(i));
        }
    }//GEN-LAST:event_onView
    
    
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btAdd;
    private javax.swing.JButton btEdit;
    private javax.swing.JButton btMoveDown;
    private javax.swing.JButton btMoveUp;
    private javax.swing.JButton btRemove;
    private javax.swing.JButton btView;
    private javax.swing.JList<E> lList;
    private javax.swing.JPanel pControls;
    private javax.swing.JScrollPane spList;
    // End of variables declaration//GEN-END:variables
}
