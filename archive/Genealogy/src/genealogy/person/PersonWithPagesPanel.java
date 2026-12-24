package genealogy.person;

import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import betterswing.editor.InvalidInputException;
import java.awt.Component;
import java.util.Objects;
import javax.swing.JPanel;



public class PersonWithPagesPanel
        extends JPanel implements EditorComponent<PersonWithPages> {
    
    public static final PersonWithPages DEFAULT_VALUE = new PersonWithPages();
    
    private PersonWithPages initial;
    
    
    
    public PersonWithPagesPanel() {
        this(null);
    }
    
    public PersonWithPagesPanel(final PersonWithPages value) {
        initComponents();
        set(value);
    }
    
    
    
    public static Confirmed<PersonWithPages>
        showCreateDialog(final Component parent) {
        return EditorDialog.showCreateDialog(parent, "Create person",
                new PersonWithPagesPanel());
    }
    
    public static Confirmed<PersonWithPages>
        showEditDialog(final Component parent, final PersonWithPages person) {
        return EditorDialog.showEditDialog(parent, "Edit person",
                new PersonWithPagesPanel(person));
    }
    
    public static void
        showViewDialog(final Component parent, final PersonWithPages person) {
        EditorDialog.showViewDialog(parent, "View person",
                new PersonWithPagesPanel(person));
    }
    
    
    
    @Override
    public void setEditable(final boolean editable) {
        pPerson.setEditable(editable);
        
        pTaufindex.setEditable(editable);
        pTaufbuch.setEditable(editable);
        pTrauungsindex.setEditable(editable);
        pTrauungsbuch.setEditable(editable);
        pSterbeindex.setEditable(editable);
        pSterbebuch.setEditable(editable);
    }
    
    @Override
    public boolean isDirty() {
        try {
            return !Objects.equals(get(), initial!=null?initial:DEFAULT_VALUE);
        } catch(final InvalidInputException ex) {
            return true;
        }
    }
    
    @Override
    public PersonWithPages get() throws InvalidInputException {
        return new PersonWithPages(
            pPerson.get(),
            pTaufindex.get(), pTaufbuch.get(),
            pTrauungsindex.get(), pTrauungsbuch.get(),
            pSterbeindex.get(), pSterbebuch.get()
        );
    }
    
    @Override
    public void set(final PersonWithPages value) {
        initial = value;
        
        final PersonWithPages p = value!=null ? value : DEFAULT_VALUE;
        
        pPerson.set(p);
        pTaufindex.set(p.getTaufindex());
        pTaufbuch.set(p.getTaufbuch());
        pTrauungsindex.set(p.getTrauungsindex());
        pTrauungsbuch.set(p.getTrauungsbuch());
        pSterbeindex.set(p.getSterbeindex());
        pSterbebuch.set(p.getSterbebuch());
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        java.awt.GridBagConstraints gridBagConstraints;

        pPerson = new genealogy.person.PersonPanel();
        pPages = new javax.swing.JPanel();
        lIndex = new javax.swing.JLabel();
        lBuch = new javax.swing.JLabel();
        lTaufe = new javax.swing.JLabel();
        lTrauung = new javax.swing.JLabel();
        lSterben = new javax.swing.JLabel();
        pTaufindex = new genealogy.matricula.MatriculaPanel();
        pTaufbuch = new genealogy.matricula.MatriculaPanel();
        pTrauungsindex = new genealogy.matricula.MatriculaPanel();
        pTrauungsbuch = new genealogy.matricula.MatriculaPanel();
        pSterbeindex = new genealogy.matricula.MatriculaPanel();
        pSterbebuch = new genealogy.matricula.MatriculaPanel();

        setLayout(new java.awt.BorderLayout());
        add(pPerson, java.awt.BorderLayout.NORTH);

        pPages.setLayout(new java.awt.GridBagLayout());

        lIndex.setText("Index");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        pPages.add(lIndex, gridBagConstraints);

        lBuch.setText("Buch");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        pPages.add(lBuch, gridBagConstraints);

        lTaufe.setText("Taufe");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        pPages.add(lTaufe, gridBagConstraints);

        lTrauung.setText("Trauung");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        pPages.add(lTrauung, gridBagConstraints);

        lSterben.setText("Sterben");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        pPages.add(lSterben, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        pPages.add(pTaufindex, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        pPages.add(pTaufbuch, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        pPages.add(pTrauungsindex, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        pPages.add(pTrauungsbuch, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        pPages.add(pSterbeindex, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        pPages.add(pSterbebuch, gridBagConstraints);

        add(pPages, java.awt.BorderLayout.CENTER);
    }// </editor-fold>//GEN-END:initComponents
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JLabel lBuch;
    private javax.swing.JLabel lIndex;
    private javax.swing.JLabel lSterben;
    private javax.swing.JLabel lTaufe;
    private javax.swing.JLabel lTrauung;
    private javax.swing.JPanel pPages;
    private genealogy.person.PersonPanel pPerson;
    private genealogy.matricula.MatriculaPanel pSterbebuch;
    private genealogy.matricula.MatriculaPanel pSterbeindex;
    private genealogy.matricula.MatriculaPanel pTaufbuch;
    private genealogy.matricula.MatriculaPanel pTaufindex;
    private genealogy.matricula.MatriculaPanel pTrauungsbuch;
    private genealogy.matricula.MatriculaPanel pTrauungsindex;
    // End of variables declaration//GEN-END:variables
}
