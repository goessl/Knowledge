package genealogy.person;

import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import betterswing.editor.InvalidInputException;
import betterswing.localdate.NullableLocalDateFormatter;
import java.awt.Component;
import java.text.ParseException;
import java.time.LocalDate;
import java.util.Objects;
import javax.swing.JPanel;



public final class PersonPanel
        extends JPanel implements EditorComponent<Person> {
    
    private static final NullableLocalDateFormatter localDateFormatter
            = new NullableLocalDateFormatter();
    public static final Person DEFAULT_VALUE = new Person();
    
    private Person initial;
    
    
    
    public PersonPanel() {
        this(null);
    }
    
    public PersonPanel(final Person value) {
        initComponents();
        set(value);
    }
    
    
    
    public static Confirmed<Person>
        showCreateDialog(final Component parent) {
        return EditorDialog.showCreateDialog(parent, "Create person",
                new PersonPanel());
    }
    
    public static Confirmed<Person>
        showEditDialog(final Component parent, final Person person) {
        return EditorDialog.showEditDialog(parent, "Edit person",
                new PersonPanel(person));
    }
    
    public static void
        showViewDialog(final Component parent, final Person person) {
        EditorDialog.showViewDialog(parent, "View person",
                new PersonPanel(person));
    }
    
    
    
    @Override
    public void setEditable(final boolean editable) {
        tfForename.setEditable(editable);
        tfSurname.setEditable(editable);
        tfBirthdate.setEditable(editable);
        tfDeathdate.setEditable(editable);
        tfBirthplace.setEditable(editable);
        tfDeathplace.setEditable(editable);
        taNotes.setEditable(editable);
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
    public Person get() throws InvalidInputException {
        final LocalDate birthdate, deathdate;
        try {
            birthdate = localDateFormatter.stringToValue(tfBirthdate.get());
        } catch(final ParseException ex) {
            throw new InvalidInputException(ex.getMessage(), tfBirthdate, ex);
        }
        try {
            deathdate = localDateFormatter.stringToValue(tfDeathdate.get());
        } catch(final ParseException ex) {
            throw new InvalidInputException(ex.getMessage(), tfDeathdate, ex);
        }
        
        return new Person(
            tfForename.get(), tfSurname.get(),
            birthdate, deathdate,
            tfBirthplace.get(), tfDeathplace.get(),
            taNotes.get()
        );
    }
    
    @Override
    public void set(final Person value) {
        initial = value;
        
        final Person p = value!=null ? value : DEFAULT_VALUE;
        
        tfForename.set(p.getForename());
        tfSurname.set(p.getSurname());
        tfBirthdate.set(localDateFormatter.valueToString(p.getBirthdate()));
        tfDeathdate.set(localDateFormatter.valueToString(p.getDeathdate()));
        tfBirthplace.set(p.getBirthplace());
        tfDeathplace.set(p.getDeathplace());
        taNotes.set(p.getNotes());
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        java.awt.GridBagConstraints gridBagConstraints;

        lForename = new javax.swing.JLabel();
        tfForename = new betterswing.text.NullableTextField();
        lSurname = new javax.swing.JLabel();
        tfSurname = new betterswing.text.NullableTextField();
        lBirthdate = new javax.swing.JLabel();
        tfBirthdate = new betterswing.text.NullableTextField();
        lDeathdate = new javax.swing.JLabel();
        tfDeathdate = new betterswing.text.NullableTextField();
        lBirthplace = new javax.swing.JLabel();
        tfBirthplace = new betterswing.text.NullableTextField();
        lDeathplace = new javax.swing.JLabel();
        tfDeathplace = new betterswing.text.NullableTextField();
        spNotes = new javax.swing.JScrollPane();
        taNotes = new betterswing.text.NullableTextArea();

        setLayout(new java.awt.GridBagLayout());

        lForename.setText("Forename:");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        add(lForename, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(tfForename, gridBagConstraints);

        lSurname.setText("Surname:");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        add(lSurname, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(tfSurname, gridBagConstraints);

        lBirthdate.setText("Birthdate:");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        add(lBirthdate, gridBagConstraints);

        tfBirthdate.setColumns(10);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(tfBirthdate, gridBagConstraints);

        lDeathdate.setText("Deathdate:");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        add(lDeathdate, gridBagConstraints);

        tfDeathdate.setColumns(10);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 3;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(tfDeathdate, gridBagConstraints);

        lBirthplace.setText("Birthplace:");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        add(lBirthplace, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(tfBirthplace, gridBagConstraints);

        lDeathplace.setText("Deathplace:");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        add(lDeathplace, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 3;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(tfDeathplace, gridBagConstraints);

        taNotes.setColumns(20);
        taNotes.setRows(5);
        spNotes.setViewportView(taNotes);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        add(spNotes, gridBagConstraints);
    }// </editor-fold>//GEN-END:initComponents
    
    
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JLabel lBirthdate;
    private javax.swing.JLabel lBirthplace;
    private javax.swing.JLabel lDeathdate;
    private javax.swing.JLabel lDeathplace;
    private javax.swing.JLabel lForename;
    private javax.swing.JLabel lSurname;
    private javax.swing.JScrollPane spNotes;
    private betterswing.text.NullableTextArea taNotes;
    private betterswing.text.NullableTextField tfBirthdate;
    private betterswing.text.NullableTextField tfBirthplace;
    private betterswing.text.NullableTextField tfDeathdate;
    private betterswing.text.NullableTextField tfDeathplace;
    private betterswing.text.NullableTextField tfForename;
    private betterswing.text.NullableTextField tfSurname;
    // End of variables declaration//GEN-END:variables
}
