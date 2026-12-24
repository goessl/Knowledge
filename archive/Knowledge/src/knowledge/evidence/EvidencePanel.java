package knowledge.evidence;

import betterswing.collections.ArrayListModel;
import betterswing.collections.ListModifications;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import betterswing.editor.InvalidInputException;
import java.awt.Component;
import java.awt.Dimension;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import javax.imageio.ImageIO;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.filechooser.FileNameExtensionFilter;
import knowledge.attributes.Attribute;
import knowledge.attributes.AttributePanel;
import knowledge.blobs.FileBlob;
import knowledge.blobs.ImmutableBlob;



public class EvidencePanel extends JPanel implements EditorComponent<Evidence>{
    
    private static final FileNameExtensionFilter FILE_FILTER =
            new FileNameExtensionFilter(
                    "Image files", ImageIO.getReaderFileSuffixes()
            );
    private static File directory = null;
    
    private ImmutableBlob blob = null;
    private final ArrayListModel<Attribute> attributes = new ArrayListModel<>();
    
    
    
    public EvidencePanel() {
        initComponents();
    }
    
    
    
    private void showError(final Exception ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(),
                ex.getClass().getSimpleName(), JOptionPane.ERROR_MESSAGE);
    }
    
    
    
    @Override
    public void setEditable(final boolean editable) {
        tfName.setEnabled(editable);
        btLoad.setEnabled(editable);
        
        btAdd.setEnabled(editable);
        btEdit.setEnabled(editable);
        btUp.setEnabled(editable);
        onDown.setEnabled(editable);
        btRemove.setEnabled(editable);
    }
    
    @Override
    public void set(final Evidence element) {
        attributes.clear();
        
        if(element != null) {
            setBlob(element.toString(), element);
            attributes.addAll(element.getAttributes());
        } else {
            setBlob(null, null);
        }
    }
    
    private void setBlob(final String name, final ImmutableBlob blob) {
        tfName.setText(name);
        this.blob = blob;
        try {
            pImage.setImage(blob!=null ? ImageIO.read(blob.getStream()) : null);
        } catch(final IOException ex) {
            pImage.setImage(null); //damaged image
        }
        pImage.setPreferredSize(new Dimension(400, 300));
    }
    
    @Override
    public Evidence get() throws InvalidInputException {
        if(blob == null) {
            throw new InvalidInputException("No file loaded.", btLoad, null);
        }
        return new Evidence(new FileBlob(tfName.getText(), blob), attributes);
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        pFileBlob = new javax.swing.JPanel();
        tfName = new javax.swing.JTextField();
        pImage = new betterswing.images.FittedImagePanel();
        pFileBlobControls = new javax.swing.JPanel();
        btLoad = new javax.swing.JButton();
        btSave = new javax.swing.JButton();
        pAttributes = new javax.swing.JPanel();
        spAttributes = new javax.swing.JScrollPane();
        lAttributes = new javax.swing.JList<>();
        pAttributeControls = new javax.swing.JPanel();
        btAdd = new javax.swing.JButton();
        btUp = new javax.swing.JButton();
        btView = new javax.swing.JButton();
        btEdit = new javax.swing.JButton();
        onDown = new javax.swing.JButton();
        btRemove = new javax.swing.JButton();

        setLayout(new java.awt.BorderLayout());

        pFileBlob.setLayout(new java.awt.BorderLayout());

        tfName.setToolTipText("File name");
        pFileBlob.add(tfName, java.awt.BorderLayout.NORTH);

        javax.swing.GroupLayout pImageLayout = new javax.swing.GroupLayout(pImage);
        pImage.setLayout(pImageLayout);
        pImageLayout.setHorizontalGroup(
            pImageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 453, Short.MAX_VALUE)
        );
        pImageLayout.setVerticalGroup(
            pImageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 140, Short.MAX_VALUE)
        );

        pFileBlob.add(pImage, java.awt.BorderLayout.CENTER);

        pFileBlobControls.setLayout(new java.awt.GridLayout(0, 1));

        btLoad.setText("📂");
        btLoad.setToolTipText("Load");
        btLoad.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onLoad(evt);
            }
        });
        pFileBlobControls.add(btLoad);

        btSave.setText("💾");
        btSave.setToolTipText("Save");
        btSave.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onSave(evt);
            }
        });
        pFileBlobControls.add(btSave);

        pFileBlob.add(pFileBlobControls, java.awt.BorderLayout.LINE_END);

        add(pFileBlob, java.awt.BorderLayout.CENTER);

        pAttributes.setLayout(new java.awt.BorderLayout());

        lAttributes.setModel(attributes);
        spAttributes.setViewportView(lAttributes);

        pAttributes.add(spAttributes, java.awt.BorderLayout.CENTER);

        pAttributeControls.setLayout(new java.awt.GridLayout(0, 1));

        btAdd.setText("＋");
        btAdd.setToolTipText("Add");
        btAdd.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onAdd(evt);
            }
        });
        pAttributeControls.add(btAdd);

        btUp.setText("˄");
        btUp.setToolTipText("Up");
        btUp.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMoveUp(evt);
            }
        });
        pAttributeControls.add(btUp);

        btView.setText("👁");
        btView.setToolTipText("View");
        btView.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btViewonView(evt);
            }
        });
        pAttributeControls.add(btView);

        btEdit.setText("✎");
        btEdit.setToolTipText("Edit");
        btEdit.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEdit(evt);
            }
        });
        pAttributeControls.add(btEdit);

        onDown.setText("˅");
        onDown.setToolTipText("Down");
        onDown.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMoveDown(evt);
            }
        });
        pAttributeControls.add(onDown);

        btRemove.setText("－");
        btRemove.setToolTipText("Remove");
        btRemove.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onRemove(evt);
            }
        });
        pAttributeControls.add(btRemove);

        pAttributes.add(pAttributeControls, java.awt.BorderLayout.EAST);

        add(pAttributes, java.awt.BorderLayout.SOUTH);
    }// </editor-fold>//GEN-END:initComponents
    
    
    
    private void onLoad(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onLoad
        final JFileChooser chooser = new JFileChooser(directory);
        chooser.setFileFilter(FILE_FILTER);
        if(chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            directory = chooser.getCurrentDirectory();
            try {
                final FileBlob fileBlob =
                        new FileBlob(chooser.getSelectedFile());
                setBlob(fileBlob.toString(), fileBlob);
            } catch(final IOException ex) {
                showError(ex);
            }
        }
    }//GEN-LAST:event_onLoad
    
    private void onSave(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onSave
        if(blob == null) {
            JOptionPane.showMessageDialog(this, "No file loaded!",
                    "Nothing to save", JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        final JFileChooser chooser = new JFileChooser(directory);
        chooser.setSelectedFile(new File(directory, tfName.getText()));
        if(chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            directory = chooser.getCurrentDirectory();
            try {
                Files.write(chooser.getSelectedFile().toPath(), blob.getData(), StandardOpenOption.CREATE_NEW);
            } catch(final IOException ex) {
                showError(ex);
            }
        }
    }//GEN-LAST:event_onSave
    
    
    
    private void onAdd(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onAdd
        final Confirmed<Attribute> attribute = AttributePanel.showCreateDialog(this);
        if(attribute.isPresent()) {
            attributes.add(attribute.get());
        }
    }//GEN-LAST:event_onAdd
    
    private void onEdit(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEdit
        final int[] indices = lAttributes.getSelectedIndices();
        if(indices.length <= 0) {
            JOptionPane.showMessageDialog(
                    this,
                    "Please select attributes to edit.",
                    "No attribute to edit!",
                    JOptionPane.WARNING_MESSAGE
            );
            return;
        }
        
        for(final int i : indices) {
            final Confirmed<Attribute> attribute = AttributePanel.showEditDialog(this, attributes.get(i));
            if(attribute.isPresent()) {
                attributes.set(i, attribute.get());
            }
        }
    }//GEN-LAST:event_onEdit
    
    private void onMoveUp(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onMoveUp
        final int[] indices = lAttributes.getSelectedIndices();
        ListModifications.moveDown(attributes, indices);
        lAttributes.setSelectedIndices(indices);
    }//GEN-LAST:event_onMoveUp
    
    private void onMoveDown(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onMoveDown
        final int[] indices = lAttributes.getSelectedIndices();
        ListModifications.moveUp(attributes, indices);
        lAttributes.setSelectedIndices(indices);
    }//GEN-LAST:event_onMoveDown
    
    private void onRemove(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onRemove
        ListModifications.remove(attributes, lAttributes.getSelectedIndices());
    }//GEN-LAST:event_onRemove

    private void btViewonView(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btViewonView
        final int[] indices = lAttributes.getSelectedIndices();
        for(final int i : indices) {
            AttributePanel.showViewDialog(this, attributes.get(i));
        }
    }//GEN-LAST:event_btViewonView
    
    
    
    public static Confirmed<Evidence>
        showCreateDialog(final Component parent) {
        final JFileChooser chooser = new JFileChooser(directory);
        chooser.setFileFilter(FILE_FILTER);
        if(chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            directory = chooser.getCurrentDirectory();
            try {
                final FileBlob fileBlob =
                        new FileBlob(chooser.getSelectedFile());
                return EditorDialog.showEditDialog(parent, "Create evidence",
                        new EvidencePanel(), new Evidence(fileBlob));
            } catch(final IOException ex) {
                JOptionPane.showMessageDialog(null, ex.getMessage(),
                        ex.getClass().getSimpleName(), JOptionPane.ERROR_MESSAGE);
            }
        }
        return new Confirmed<>();
    }
    
    public static Confirmed<Evidence>
        showEditDialog(final Component parent, final Evidence initial) {
        return EditorDialog.showEditDialog(parent, "Edit evidence",
                new EvidencePanel(), initial);
    }
    
    public static void
        showViewDialog(final Component parent, final Evidence value) {
        EditorDialog.showViewDialog(parent, "View evidence",
                new EvidencePanel(), value);
    }
    
    
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btAdd;
    private javax.swing.JButton btEdit;
    private javax.swing.JButton btLoad;
    private javax.swing.JButton btRemove;
    private javax.swing.JButton btSave;
    private javax.swing.JButton btUp;
    private javax.swing.JButton btView;
    private javax.swing.JList<Attribute> lAttributes;
    private javax.swing.JButton onDown;
    private javax.swing.JPanel pAttributeControls;
    private javax.swing.JPanel pAttributes;
    private javax.swing.JPanel pFileBlob;
    private javax.swing.JPanel pFileBlobControls;
    private betterswing.images.FittedImagePanel pImage;
    private javax.swing.JScrollPane spAttributes;
    private javax.swing.JTextField tfName;
    // End of variables declaration//GEN-END:variables
}
