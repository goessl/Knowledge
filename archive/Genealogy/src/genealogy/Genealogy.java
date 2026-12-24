package genealogy;

import betterswing.collections.tables.ListTableWrapper;
import betterswing.editor.Confirmed;
import betterswing.localdate.NullableLocalDateFormatter;
import database.SqlExceptions;
import genealogy.ahnentafel.Ahnentafel;
import genealogy.person.PersonWithPages;
import genealogy.person.PersonWithPagesPanel;
import java.awt.Component;
import java.awt.EventQueue;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.Consumer;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;
import wizard.ConnectionSettings;
import wizard.DatabaseWizard;



public class Genealogy extends JFrame {
    private final Ahnentafel ahnentafel;
    
    
    public Genealogy(final Ahnentafel ahnentafel) throws NullPointerException {
        this.ahnentafel = Objects.requireNonNull(ahnentafel);
        initComponents();
        
        final NullableLocalDateFormatter formatter
                = new NullableLocalDateFormatter();
        tMain.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            protected void setValue(final Object value) {
                setEnabled(value != null);
                if(value == null) {
                    setText("<null>");
                } else if(value instanceof LocalDate) {
                    setText(formatter.valueToString((LocalDate)value));
                } else {
                    super.setValue(value);
                }
            }
        });
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        spMain = new javax.swing.JScrollPane();
        tMain = new JTable(new ListTableWrapper<>(ahnentafel.getColumns(), ahnentafel));
        mbMenuBar = new javax.swing.JMenuBar();
        mPerson = new javax.swing.JMenu();
        miPersonAdd = new javax.swing.JMenuItem();
        miPersonEdit = new javax.swing.JMenuItem();
        miPersonView = new javax.swing.JMenuItem();
        miPersonRemove = new javax.swing.JMenuItem();

        setDefaultCloseOperation(javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE);
        setTitle("Genealogy");
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosing(java.awt.event.WindowEvent evt) {
                onWindowClosing(evt);
            }
        });

        spMain.setViewportView(tMain);

        getContentPane().add(spMain, java.awt.BorderLayout.CENTER);

        mPerson.setText("Person");

        miPersonAdd.setText("Add");
        miPersonAdd.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onPersonAdd(evt);
            }
        });
        mPerson.add(miPersonAdd);

        miPersonEdit.setText("Edit");
        miPersonEdit.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onPersonEdit(evt);
            }
        });
        mPerson.add(miPersonEdit);

        miPersonView.setText("View");
        miPersonView.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onPersonView(evt);
            }
        });
        mPerson.add(miPersonView);

        miPersonRemove.setText("Remove");
        miPersonRemove.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onPersonRemove(evt);
            }
        });
        mPerson.add(miPersonRemove);

        mbMenuBar.add(mPerson);

        setJMenuBar(mbMenuBar);

        pack();
    }// </editor-fold>//GEN-END:initComponents
    
    
    
    private OptionalInt askKey(
            final String title, final Consumer<Integer> predicate) {
        while(true) {
            final String input = JOptionPane.showInputDialog(
                    this, "Key:",
                    title, JOptionPane.QUESTION_MESSAGE
            );
            if(input == null) { //aborted
                return OptionalInt.empty();
            }
            try {
                final int value = Integer.parseInt(input);
                Ahnentafel.requireKey(value);
                predicate.accept(value);
                return OptionalInt.of(value);
            } catch(final IndexOutOfBoundsException ex) {
                JOptionPane.showMessageDialog(
                        this, ex.getMessage(),
                        "IndexOutOfBoundsException", JOptionPane.ERROR_MESSAGE
                );
            } catch(final NumberFormatException ex) {
                JOptionPane.showMessageDialog(
                        this, ex.getMessage(),
                        "NumberFormatException", JOptionPane.ERROR_MESSAGE
                );
            }
        }
    }
    
    
    private void onPersonAdd(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onPersonAdd
        final OptionalInt index = askKey("Add person",
                (final Integer value) -> {
            if(ahnentafel.containsKey(value)) {
                throw new IndexOutOfBoundsException("Index already occupied!");
            }
        });
        if(index.isPresent()) {
            final Confirmed<PersonWithPages> person
                    = PersonWithPagesPanel.showCreateDialog(this);
            if(person.isPresent()) {
                try {
                    ahnentafel.put(index.getAsInt(), person.get());
                } catch(final SQLException ex) {
                    showError(this, ex);
                }
            }
        }
    }//GEN-LAST:event_onPersonAdd
    
    private void onPersonEdit(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onPersonEdit
        final OptionalInt index = askKey("Edit person",
                (final Integer value) -> {
            if(!ahnentafel.containsKey(value)) {
                throw new IndexOutOfBoundsException("Index unoccupied!");
            }
        });
        if(index.isPresent()) {
            try {
                final Confirmed<PersonWithPages> person
                        = PersonWithPagesPanel.showEditDialog(
                                this, ahnentafel.get(index.getAsInt())
                        );
                if(person.isPresent()) {
                    ahnentafel.put(index.getAsInt(), person.get());
                }
            } catch(final SQLException ex) {
                showError(this, ex);
            }
        }
    }//GEN-LAST:event_onPersonEdit
    
    private void onPersonView(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onPersonView
        final OptionalInt index = askKey("View person", (final Integer value) -> {
            if(!ahnentafel.containsKey(value)) {
                throw new IndexOutOfBoundsException("Index unoccupied!");
            }
        });
        if(index.isPresent()) {
            try {
                PersonWithPagesPanel.showViewDialog(
                        this, ahnentafel.get(index.getAsInt())
                );
            } catch(final SQLException ex) {
                showError(this, ex);
            }
        }
    }//GEN-LAST:event_onPersonView
    
    private void onPersonRemove(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onPersonRemove
        final OptionalInt index = askKey("Remove person", (final Integer value) -> {
            if(!ahnentafel.containsKey(value)) {
                throw new IndexOutOfBoundsException("Index unoccupied!");
            }
        });
        if(index.isPresent()) {
            try {
            ahnentafel.remove(index.getAsInt());
            } catch(final SQLException ex) {
                showError(this, ex);
            }
        }
    }//GEN-LAST:event_onPersonRemove
    
    private static void showError(final Component parent, final SQLException ex) {
        JOptionPane.showMessageDialog(
                parent, SqlExceptions.describe(ex),
                "SQLException", JOptionPane.ERROR_MESSAGE
        );
        if(parent == null) {
            //never disposes itself, would keep the program running
            JOptionPane.getRootFrame().dispose();
        }
    }
    
    private void onWindowClosing(java.awt.event.WindowEvent evt) {//GEN-FIRST:event_onWindowClosing
        if(JOptionPane.showConfirmDialog(
                this,
                "Do you really want to exit?",
                "Exit?",
                JOptionPane.YES_NO_OPTION
        ) == JOptionPane.YES_OPTION) {
            dispose();
        }
    }//GEN-LAST:event_onWindowClosing
    
    
    private static void open(final ConnectionSettings settings) {
        try {
            final Connection connection = DriverManager.getConnection(
                    settings.getUrl(), settings.getUsername(), settings.getPassword());
            try {
                final Genealogy frame = new Genealogy(new Ahnentafel(connection));
                frame.addWindowListener(new WindowAdapter() {
                    @Override
                    public void windowClosed(final WindowEvent evt) {
                        //HSQLDB only frees deleted BLOBs on a checkpoint
                        try(final Connection c = connection;
                                final Statement statement = c.createStatement()) {
                            statement.execute("CHECKPOINT");
                        } catch(final SQLException ex) {
                            showError(null, ex);
                        }
                    }
                });
                frame.setVisible(true);
            } catch(final SQLException ex) {
                try {
                    connection.close();
                } catch(final SQLException closeEx) {
                    ex.addSuppressed(closeEx);
                }
                throw ex;
            }
        } catch(final SQLException ex) {
            showError(null, ex);
        }
    }
    
    public static void main(final String args[]) {
        /* Set the Nimbus look and feel */
        //<editor-fold defaultstate="collapsed" desc=" Look and feel setting code (optional) ">
        /* If Nimbus (introduced in Java SE 6) is not available, stay with the default look and feel.
         * For details see http://download.oracle.com/javase/tutorial/uiswing/lookandfeel/plaf.html 
         */
        try {
            for(final javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
                if("Nimbus".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch(final ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException ex) {
            java.util.logging.Logger.getLogger(Genealogy.class.getName()).log(
                    java.util.logging.Level.SEVERE, null, ex
            );
        }
        //</editor-fold>
        
        EventQueue.invokeLater(() -> {
            final Confirmed<ConnectionSettings> settings = DatabaseWizard.showDialog(null);
            if(settings.isPresent()) {
                open(settings.get());
            }
        });
    }
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JMenu mPerson;
    private javax.swing.JMenuBar mbMenuBar;
    private javax.swing.JMenuItem miPersonAdd;
    private javax.swing.JMenuItem miPersonEdit;
    private javax.swing.JMenuItem miPersonRemove;
    private javax.swing.JMenuItem miPersonView;
    private javax.swing.JScrollPane spMain;
    private javax.swing.JTable tMain;
    // End of variables declaration//GEN-END:variables
}
