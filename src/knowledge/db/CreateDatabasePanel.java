package knowledge.db;

import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import betterswing.wizards.Credentials;
import betterswing.wizards.SignUpPanel;
import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;



public class CreateDatabasePanel extends JPanel implements EditorComponent<ConnectionSettings> {
    
    public static final String MEMORY_PREFIX = "jdbc:hsqldb:mem:";
    public static final String FILE_PREFIX = "jdbc:hsqldb:file:";
    public static final String FILE_SUFFIX = ";shutdown=true";
    
    public static final ConnectionSettings DEFAULT = new ConnectionSettings(FILE_PREFIX+FILE_SUFFIX, "SA", "");
    
    private ConnectionSettings initial = DEFAULT;
    private boolean editable = true;
    
    
    
    public CreateDatabasePanel() {
        initComponents();
        
        final DocumentListener update = new DocumentListener() {
            @Override public void insertUpdate(final DocumentEvent event) { updateUrl(); }
            @Override public void removeUpdate(final DocumentEvent event) { updateUrl(); }
            @Override public void changedUpdate(final DocumentEvent event) { updateUrl(); }
        };
        tfMemoryName.getDocument().addDocumentListener(update);
        tfFilePath.getDocument().addDocumentListener(update);
        tfCustomUrl.getDocument().addDocumentListener(update);
        updateEnabled();
    }
    
    
    
    private void updateUrl() {
        if(rbMemory.isSelected()) {
            tfUrl.setText(MEMORY_PREFIX + tfMemoryName.getText());
        } else if(rbFile.isSelected()) {
            tfUrl.setText(FILE_PREFIX + tfFilePath.getText() + FILE_SUFFIX);
        } else if(rbCustom.isSelected()) {
            tfUrl.setText(tfCustomUrl.getText());
        } else {
            throw new IllegalStateException();
        }
    }
    
    
    
    @Override
    public void setEnabled(final boolean enabled) {
        super.setEnabled(enabled);
        tfUrl.setEnabled(enabled);
        pCredentials.setEnabled(enabled);
        updateEnabled();
    }
    
    @Override
    public void setEditable(final boolean editable) {
        this.editable = editable;
        
        tfMemoryName.setEditable(editable);
        
        tfFilePath.setEditable(editable);
        
        tfCustomUrl.setEditable(editable);
        
        pCredentials.setEditable(editable);
        
        updateEnabled();
    }
    
    private void updateEnabled() {
        final boolean enabled = isEnabled();
        
        rbMemory.setEnabled(enabled && editable);
        rbFile.setEnabled(enabled && editable);
        rbCustom.setEnabled(enabled && editable);
        
        final boolean memoryEnabled = enabled && rbMemory.isSelected();
        pMemory.setEnabled(memoryEnabled);
        lMemoryName.setEnabled(memoryEnabled);
        tfMemoryName.setEnabled(memoryEnabled);
        
        final boolean fileEnabled = enabled && rbFile.isSelected();
        pFile.setEnabled(fileEnabled);
        lFilePath.setEnabled(fileEnabled);
        tfFilePath.setEnabled(fileEnabled);
        btFilePath.setEnabled(fileEnabled && editable);
        
        final boolean customEnabled = enabled && rbCustom.isSelected();
        pCustom.setEnabled(customEnabled);
        tfCustomUrl.setEnabled(customEnabled);
        
        updateUrl();
    }
    
    @Override
    public boolean isDirty() {
        try {
            return !entered().equals(initial);
        } catch(final InvalidInputException ex) {
            return true;
        }
    }
    
    /** @return what's entered, complete or not */
    private ConnectionSettings entered() throws InvalidInputException {
        return new ConnectionSettings(tfUrl.getText(), pCredentials.get());
    }
    
    @Override
    public ConnectionSettings get() throws InvalidInputException {
        if(rbMemory.isSelected() && tfMemoryName.getText().trim().isEmpty()) {
            throw new InvalidInputException("Enter a name.", tfMemoryName, null);
        }
        if(rbFile.isSelected() && tfFilePath.getText().trim().isEmpty()) {
            throw new InvalidInputException("Choose a file.", tfFilePath, null);
        }
        return entered();
    }
    
    @Override
    public void set(final ConnectionSettings value) {
        initial = value!=null ? value : DEFAULT;
        
        if(initial.getUrl()!=null && initial.getUrl().startsWith(MEMORY_PREFIX)) {
            rbMemory.setSelected(true);
            tfMemoryName.setText(initial.getUrl().substring(MEMORY_PREFIX.length()));
        
        } else if(initial.getUrl()!=null && initial.getUrl().startsWith(FILE_PREFIX)) {
            rbFile.setSelected(true);
            if(initial.getUrl().endsWith(FILE_SUFFIX)) {
                tfFilePath.setText(initial.getUrl().substring(FILE_PREFIX.length(), initial.getUrl().length()-FILE_SUFFIX.length()));
            } else {
                tfFilePath.setText(initial.getUrl().substring(FILE_PREFIX.length()));
            }
            
        } else {
            rbCustom.setSelected(true);
            tfCustomUrl.setText(initial.getUrl());
        }
        
        pCredentials.set(new Credentials(initial.getUsername(), initial.getPassword()));
        
        updateEnabled();
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        java.awt.GridBagConstraints gridBagConstraints;

        bgMemoryFileCustom = new javax.swing.ButtonGroup();
        rbMemory = new javax.swing.JRadioButton();
        pMemory = new javax.swing.JPanel();
        lMemoryName = new javax.swing.JLabel();
        tfMemoryName = new javax.swing.JTextField();
        rbFile = new javax.swing.JRadioButton();
        pFile = new javax.swing.JPanel();
        lFilePath = new javax.swing.JLabel();
        tfFilePath = new javax.swing.JTextField();
        btFilePath = new javax.swing.JButton();
        rbCustom = new javax.swing.JRadioButton();
        pCustom = new javax.swing.JPanel();
        tfCustomUrl = new javax.swing.JTextField();
        tfUrl = new JTextField(initial.getUrl());
        pCredentials = new SignUpPanel(new Credentials(initial.getUsername(), initial.getPassword()));

        setLayout(new java.awt.GridBagLayout());

        bgMemoryFileCustom.add(rbMemory);
        rbMemory.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMemoryFileCustom(evt);
            }
        });
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        add(rbMemory, gridBagConstraints);

        pMemory.setBorder(javax.swing.BorderFactory.createTitledBorder("Memory, lost on closing"));
        pMemory.setLayout(new java.awt.BorderLayout());

        lMemoryName.setText("Name:");
        pMemory.add(lMemoryName, java.awt.BorderLayout.WEST);
        pMemory.add(tfMemoryName, java.awt.BorderLayout.CENTER);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(pMemory, gridBagConstraints);

        bgMemoryFileCustom.add(rbFile);
        rbFile.setSelected(true);
        rbFile.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMemoryFileCustom(evt);
            }
        });
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        add(rbFile, gridBagConstraints);

        pFile.setBorder(javax.swing.BorderFactory.createTitledBorder("File"));
        pFile.setEnabled(false);
        pFile.setLayout(new java.awt.BorderLayout());

        lFilePath.setText("Path:");
        lFilePath.setEnabled(false);
        pFile.add(lFilePath, java.awt.BorderLayout.WEST);

        tfFilePath.setEnabled(false);
        pFile.add(tfFilePath, java.awt.BorderLayout.CENTER);

        btFilePath.setText("Choose");
        btFilePath.setEnabled(false);
        btFilePath.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onFilePathChoose(evt);
            }
        });
        pFile.add(btFilePath, java.awt.BorderLayout.EAST);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(pFile, gridBagConstraints);

        bgMemoryFileCustom.add(rbCustom);
        rbCustom.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMemoryFileCustom(evt);
            }
        });
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        add(rbCustom, gridBagConstraints);

        pCustom.setBorder(javax.swing.BorderFactory.createTitledBorder("Custom"));
        pCustom.setEnabled(false);
        pCustom.setLayout(new java.awt.BorderLayout());

        tfCustomUrl.setEnabled(false);
        pCustom.add(tfCustomUrl, java.awt.BorderLayout.CENTER);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(pCustom, gridBagConstraints);

        tfUrl.setEditable(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(tfUrl, gridBagConstraints);

        pCredentials.setBorder(javax.swing.BorderFactory.createTitledBorder("Credentials"));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(pCredentials, gridBagConstraints);
    }// </editor-fold>//GEN-END:initComponents
    
    private void onMemoryFileCustom(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onMemoryFileCustom
        updateEnabled();
    }//GEN-LAST:event_onMemoryFileCustom
    
    private void onFilePathChoose(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onFilePathChoose
        final JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("HSQLDB database", "script", "properties"));
        if(chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            tfFilePath.setText(DatabaseWizard.withoutExtension(
                    chooser.getSelectedFile().getPath()
            ));
        }
    }//GEN-LAST:event_onFilePathChoose
    
    
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.ButtonGroup bgMemoryFileCustom;
    private javax.swing.JButton btFilePath;
    private javax.swing.JLabel lFilePath;
    private javax.swing.JLabel lMemoryName;
    private betterswing.wizards.SignUpPanel pCredentials;
    private javax.swing.JPanel pCustom;
    private javax.swing.JPanel pFile;
    private javax.swing.JPanel pMemory;
    private javax.swing.JRadioButton rbCustom;
    private javax.swing.JRadioButton rbFile;
    private javax.swing.JRadioButton rbMemory;
    private javax.swing.JTextField tfCustomUrl;
    private javax.swing.JTextField tfFilePath;
    private javax.swing.JTextField tfMemoryName;
    private javax.swing.JTextField tfUrl;
    // End of variables declaration//GEN-END:variables
}
