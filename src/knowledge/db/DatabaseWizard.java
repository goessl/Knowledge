package knowledge.db;

import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import betterswing.editor.InvalidInputException;
import java.awt.CardLayout;
import java.awt.Component;
import javax.swing.JPanel;



public class DatabaseWizard extends JPanel implements EditorComponent<ConnectionSettings> {
    
    private EditorComponent<ConnectionSettings> active;
    
    
    
    public DatabaseWizard() {
        initComponents();
        active = pOpen;
    }
    
    
    
    public static Confirmed<ConnectionSettings> showDialog(final Component parent) {
        return EditorDialog.showCreateDialog(parent, "Database", new DatabaseWizard());
    }
    
    /** A database consists of several files, its URL names them without extension: "St. Georgen" has none. */
    static String withoutExtension(final String path) {
        return path.replaceFirst("\\.(script|properties|data|log|lobs|backup)$", "");
    }
    
    
    
    @Override
    public void setEnabled(final boolean enabled) {
        super.setEnabled(enabled);
        btOpenExisting.setEnabled(enabled);
        btCreateNew.setEnabled(enabled);
        pOpen.setEnabled(enabled);
        pCreate.setEnabled(enabled);
    }
    
    @Override
    public void setEditable(final boolean editable) {
        btOpenExisting.setEnabled(editable);
        btCreateNew.setEnabled(editable);
        pOpen.setEditable(editable);
        pCreate.setEditable(editable);
    }
    
    @Override
    public boolean isDirty() {
        return pOpen.isDirty() || pCreate.isDirty();
    }
    
    @Override
    public ConnectionSettings get() throws InvalidInputException {
        return active.get();
    }
    
    @Override
    public void set(final ConnectionSettings value) {
        pOpen.set(value);
        pCreate.set(null);
        onOpenExisting(null);
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        pNorth = new javax.swing.JPanel();
        btOpenExisting = new javax.swing.JButton();
        btCreateNew = new javax.swing.JButton();
        pMain = new javax.swing.JPanel();
        pOpen = new knowledge.db.OpenDatabasePanel();
        pCreate = new knowledge.db.CreateDatabasePanel();

        setLayout(new java.awt.BorderLayout());

        btOpenExisting.setText("Open existing");
        btOpenExisting.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onOpenExisting(evt);
            }
        });
        pNorth.add(btOpenExisting);

        btCreateNew.setText("Create new");
        btCreateNew.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onCreateNew(evt);
            }
        });
        pNorth.add(btCreateNew);

        add(pNorth, java.awt.BorderLayout.NORTH);

        pMain.setLayout(new java.awt.CardLayout());
        pMain.add(pOpen, "open");
        pMain.add(pCreate, "create");

        add(pMain, java.awt.BorderLayout.CENTER);
    }// </editor-fold>//GEN-END:initComponents
    
    private void onOpenExisting(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onOpenExisting
        ((CardLayout)pMain.getLayout()).show(pMain, "open");
        active = pOpen;
    }//GEN-LAST:event_onOpenExisting
    
    private void onCreateNew(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onCreateNew
        ((CardLayout)pMain.getLayout()).show(pMain, "create");
        active = pCreate;
    }//GEN-LAST:event_onCreateNew
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btCreateNew;
    private javax.swing.JButton btOpenExisting;
    private knowledge.db.CreateDatabasePanel pCreate;
    private javax.swing.JPanel pMain;
    private javax.swing.JPanel pNorth;
    private knowledge.db.OpenDatabasePanel pOpen;
    // End of variables declaration//GEN-END:variables
}
