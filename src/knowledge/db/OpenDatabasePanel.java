package knowledge.db;

import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import betterswing.wizards.Credentials;
import betterswing.wizards.LoginPanel;
import java.net.URI;
import java.net.URISyntaxException;
import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;



public class OpenDatabasePanel extends JPanel implements EditorComponent<ConnectionSettings> {
    
    public static final String FILE_PREFIX = "jdbc:hsqldb:file:";
    public static final String FILE_SUFFIX = ";ifexists=true;shutdown=true";
    public static final String SERVER_PREFIX = "jdbc:hsqldb:hsql:";
    public static final String SERVERS_PREFIX = "jdbc:hsqldb:hsqls:";
    
    public static final ConnectionSettings DEFAULT = new ConnectionSettings(FILE_PREFIX+FILE_SUFFIX, "SA", "");
    
    private ConnectionSettings initial = DEFAULT;
    private boolean editable = true;
    
    
    
    public OpenDatabasePanel() {
        initComponents();
        
        final DocumentListener update = new DocumentListener() {
            @Override public void insertUpdate(final DocumentEvent event) { updateUrl(); }
            @Override public void removeUpdate(final DocumentEvent event) { updateUrl(); }
            @Override public void changedUpdate(final DocumentEvent event) { updateUrl(); }
        };
        tfFilePath.getDocument().addDocumentListener(update);
        tfHost.getDocument().addDocumentListener(update);
        tfPort.getDocument().addDocumentListener(update);
        tfAlias.getDocument().addDocumentListener(update);
        cbTls.addActionListener(event -> updateUrl());
        tfCustomUrl.getDocument().addDocumentListener(update);
    }
    
    private void updateUrl() {
        if(rbFile.isSelected()) {
            tfUrl.setText(FILE_PREFIX + tfFilePath.getText() + FILE_SUFFIX);
        } else if(rbServer.isSelected()) {
            tfUrl.setText((cbTls.isSelected() ? SERVERS_PREFIX : SERVER_PREFIX) + "//" + tfHost.getText()
                    + (tfPort.getText().isEmpty() ? "" : ":" + tfPort.getText()) + '/' + tfAlias.getText());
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
        
        tfFilePath.setEditable(editable);
        
        tfHost.setEditable(editable);
        tfPort.setEditable(editable);
        tfAlias.setEditable(editable);
        
        tfCustomUrl.setEditable(editable);
        
        pCredentials.setEditable(editable);
        
        updateEnabled();
    }
    
    private void updateEnabled() {
        final boolean enabled = isEnabled();
        
        rbFile.setEnabled(enabled && editable);
        rbServer.setEnabled(enabled && editable);
        rbCustom.setEnabled(enabled && editable);
        
        final boolean fileEnabled = enabled && rbFile.isSelected();
        pFile.setEnabled(fileEnabled);
        lFilePath.setEnabled(fileEnabled);
        tfFilePath.setEnabled(fileEnabled);
        btFilePath.setEnabled(fileEnabled && editable);
        
        final boolean serverEnabled = enabled && rbServer.isSelected();
        pServer.setEnabled(serverEnabled);
        lHost.setEnabled(serverEnabled);
        tfHost.setEnabled(serverEnabled);
        lPort.setEnabled(serverEnabled);
        tfPort.setEnabled(serverEnabled);
        lAlias.setEnabled(serverEnabled);
        tfAlias.setEnabled(serverEnabled);
        cbTls.setEnabled(serverEnabled && editable);
        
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
        if(rbFile.isSelected() && tfFilePath.getText().trim().isEmpty()) {
            throw new InvalidInputException("Choose a file.", tfFilePath, null);
        }
        return entered();
    }
    
    @Override
    public void set(final ConnectionSettings value) {
        initial = value!=null ? value : DEFAULT;
        
        if(initial.getUrl()!=null && initial.getUrl().startsWith(FILE_PREFIX)) {
            rbFile.setSelected(true);
            if(initial.getUrl().endsWith(FILE_SUFFIX)) {
                tfFilePath.setText(initial.getUrl().substring(FILE_PREFIX.length(), initial.getUrl().length()-FILE_SUFFIX.length()));
            } else {
                tfFilePath.setText(initial.getUrl().substring(FILE_PREFIX.length()));
            }
            
        } else if(serverUri(initial.getUrl()) != null) {
            final URI server = serverUri(initial.getUrl());
            rbServer.setSelected(true);
            cbTls.setSelected("hsqls".equals(server.getScheme()));
            tfHost.setText(server.getHost());
            tfPort.setText(server.getPort()<0 ? "" : Integer.toString(server.getPort()));
            tfAlias.setText(server.getRawPath().substring(1));
        
        } else {
            rbCustom.setSelected(true);
            tfCustomUrl.setText(initial.getUrl());
        }
        
        pCredentials.set(new Credentials(initial.getUsername(), initial.getPassword()));
        
        updateEnabled();
    }
    
    /** jdbc:hsqldb:hsql[s]://host[:port]/alias as URI hsql[s]://host[:port]/alias; null if url isn't one. */
    private static URI serverUri(final String url) {
        if(url==null || !(url.startsWith(SERVER_PREFIX + "//") || url.startsWith(SERVERS_PREFIX + "//"))) {
            return null;
        }
        try {
            final URI uri = new URI(url.substring("jdbc:hsqldb:".length()));
            return uri.getHost()!=null && uri.getRawPath().startsWith("/") ? uri : null;
        } catch(final URISyntaxException ex) {
            return null;
        }
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        java.awt.GridBagConstraints gridBagConstraints;

        bgFileServerCustom = new javax.swing.ButtonGroup();
        rbFile = new javax.swing.JRadioButton();
        pFile = new javax.swing.JPanel();
        lFilePath = new javax.swing.JLabel();
        tfFilePath = new javax.swing.JTextField();
        btFilePath = new javax.swing.JButton();
        rbServer = new javax.swing.JRadioButton();
        pServer = new javax.swing.JPanel();
        lHost = new javax.swing.JLabel();
        tfHost = new javax.swing.JTextField();
        lPort = new javax.swing.JLabel();
        tfPort = new javax.swing.JTextField();
        lAlias = new javax.swing.JLabel();
        tfAlias = new javax.swing.JTextField();
        cbTls = new javax.swing.JCheckBox();
        rbCustom = new javax.swing.JRadioButton();
        pCustom = new javax.swing.JPanel();
        tfCustomUrl = new javax.swing.JTextField();
        tfUrl = new JTextField(initial.getUrl());
        pCredentials = new LoginPanel(new Credentials(initial.getUsername(), initial.getPassword()));

        setLayout(new java.awt.GridBagLayout());

        bgFileServerCustom.add(rbFile);
        rbFile.setSelected(true);
        rbFile.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onFileServerCustom(evt);
            }
        });
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        add(rbFile, gridBagConstraints);

        pFile.setBorder(javax.swing.BorderFactory.createTitledBorder("File"));
        pFile.setLayout(new java.awt.BorderLayout());

        lFilePath.setText("Path:");
        pFile.add(lFilePath, java.awt.BorderLayout.WEST);
        pFile.add(tfFilePath, java.awt.BorderLayout.CENTER);

        btFilePath.setText("Choose");
        btFilePath.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onFilePathChoose(evt);
            }
        });
        pFile.add(btFilePath, java.awt.BorderLayout.EAST);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(pFile, gridBagConstraints);

        bgFileServerCustom.add(rbServer);
        rbServer.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onFileServerCustom(evt);
            }
        });
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        add(rbServer, gridBagConstraints);

        pServer.setBorder(javax.swing.BorderFactory.createTitledBorder("Server"));
        pServer.setEnabled(false);
        pServer.setLayout(new java.awt.GridBagLayout());

        lHost.setText("Host:");
        lHost.setEnabled(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        pServer.add(lHost, gridBagConstraints);

        tfHost.setEnabled(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        pServer.add(tfHost, gridBagConstraints);

        lPort.setText("Port:");
        lPort.setEnabled(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        pServer.add(lPort, gridBagConstraints);

        tfPort.setEnabled(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        pServer.add(tfPort, gridBagConstraints);

        lAlias.setText("Alias:");
        lAlias.setEnabled(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        pServer.add(lAlias, gridBagConstraints);

        tfAlias.setEnabled(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        pServer.add(tfAlias, gridBagConstraints);

        cbTls.setText("Use TLS (hsqls)");
        cbTls.setEnabled(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        pServer.add(cbTls, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        add(pServer, gridBagConstraints);

        bgFileServerCustom.add(rbCustom);
        rbCustom.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onFileServerCustom(evt);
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
    
    private void onFileServerCustom(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onFileServerCustom
        updateEnabled();
    }//GEN-LAST:event_onFileServerCustom
    
    private void onFilePathChoose(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onFilePathChoose
        final JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("HSQLDB database", "script", "properties"));
        if(chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            tfFilePath.setText(DatabaseWizard.withoutExtension(
                    chooser.getSelectedFile().getPath()
            ));
        }
    }//GEN-LAST:event_onFilePathChoose
    
    
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.ButtonGroup bgFileServerCustom;
    private javax.swing.JButton btFilePath;
    private javax.swing.JCheckBox cbTls;
    private javax.swing.JLabel lAlias;
    private javax.swing.JLabel lFilePath;
    private javax.swing.JLabel lHost;
    private javax.swing.JLabel lPort;
    private betterswing.wizards.LoginPanel pCredentials;
    private javax.swing.JPanel pCustom;
    private javax.swing.JPanel pFile;
    private javax.swing.JPanel pServer;
    private javax.swing.JRadioButton rbCustom;
    private javax.swing.JRadioButton rbFile;
    private javax.swing.JRadioButton rbServer;
    private javax.swing.JTextField tfAlias;
    private javax.swing.JTextField tfCustomUrl;
    private javax.swing.JTextField tfFilePath;
    private javax.swing.JTextField tfHost;
    private javax.swing.JTextField tfPort;
    private javax.swing.JTextField tfUrl;
    // End of variables declaration//GEN-END:variables
}
