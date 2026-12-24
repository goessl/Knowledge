package knowledge;

import knowledge.knowledge.Knowledge;
import betterswing.collections.ListModifications;
import betterswing.editor.Confirmed;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.nio.file.Files;
import java.util.List;
import java.util.logging.Level;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import knowledge.evidence.Evidence;
import knowledge.evidence.EvidencePanel;



public class KnowledgeFrame extends JFrame {
    
    private static final java.util.logging.Logger logger = java.util.logging.Logger.getLogger(KnowledgeFrame.class.getName());
    private final Knowledge knowledge = new Knowledge();
    
    
    
    public KnowledgeFrame() {
        initComponents();
        knowledge.addListDataListener(new ListDataListener() {
            @Override
            public void intervalAdded(final ListDataEvent e) {
                refreshKnowledgeTree();
            }
            @Override
            public void intervalRemoved(final ListDataEvent e) {
                refreshKnowledgeTree();
            }
            @Override
            public void contentsChanged(final ListDataEvent e) {
                refreshKnowledgeTree();
            }
        });
    }
    
    private void refreshKnowledgeTree() {
        tKnowledge.setModel(knowledge.knowledgeTree());
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        pMain = new javax.swing.JSplitPane();
        pEvidenceList = new javax.swing.JPanel();
        spEvidenceList = new javax.swing.JScrollPane();
        lEvidenceList = new javax.swing.JList<>();
        pEvidenceListControls = new javax.swing.JPanel();
        btEvidenceListAdd = new javax.swing.JButton();
        btEvidenceListUp = new javax.swing.JButton();
        btEvidenceListEdit = new javax.swing.JButton();
        btEvidenceListView = new javax.swing.JButton();
        btEvidenceListDown = new javax.swing.JButton();
        btEvidenceListRemove = new javax.swing.JButton();
        pKnowledge = new javax.swing.JPanel();
        spKnowledge = new javax.swing.JScrollPane();
        tKnowledge = new javax.swing.JTree();
        mbMenuBar = new javax.swing.JMenuBar();
        mFile = new javax.swing.JMenu();
        miLoad = new javax.swing.JMenuItem();
        miSave = new javax.swing.JMenuItem();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);

        pEvidenceList.setLayout(new java.awt.BorderLayout());

        lEvidenceList.setModel(knowledge);
        spEvidenceList.setViewportView(lEvidenceList);

        pEvidenceList.add(spEvidenceList, java.awt.BorderLayout.CENTER);

        pEvidenceListControls.setLayout(new java.awt.GridLayout(0, 1));

        btEvidenceListAdd.setText("＋");
        btEvidenceListAdd.setToolTipText("Add");
        btEvidenceListAdd.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListAdd(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListAdd);

        btEvidenceListUp.setText("˄");
        btEvidenceListUp.setToolTipText("Up");
        btEvidenceListUp.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListUp(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListUp);

        btEvidenceListEdit.setText("✎");
        btEvidenceListEdit.setToolTipText("Edit");
        btEvidenceListEdit.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListEdit(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListEdit);

        btEvidenceListView.setText("👁");
        btEvidenceListView.setToolTipText("View");
        btEvidenceListView.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListView(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListView);

        btEvidenceListDown.setText("˅");
        btEvidenceListDown.setToolTipText("Down");
        btEvidenceListDown.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListDown(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListDown);

        btEvidenceListRemove.setText("－");
        btEvidenceListRemove.setToolTipText("Remove");
        btEvidenceListRemove.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListRemove(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListRemove);

        pEvidenceList.add(pEvidenceListControls, java.awt.BorderLayout.EAST);

        pMain.setLeftComponent(pEvidenceList);

        pKnowledge.setLayout(new java.awt.BorderLayout());

        tKnowledge.setModel(knowledge.knowledgeTree());
        spKnowledge.setViewportView(tKnowledge);

        pKnowledge.add(spKnowledge, java.awt.BorderLayout.CENTER);

        pMain.setRightComponent(pKnowledge);

        getContentPane().add(pMain, java.awt.BorderLayout.CENTER);

        mFile.setText("File");

        miLoad.setText("Load project");
        miLoad.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onLoad(evt);
            }
        });
        mFile.add(miLoad);

        miSave.setText("Save project");
        mFile.add(miSave);

        mbMenuBar.add(mFile);

        setJMenuBar(mbMenuBar);

        pack();
    }// </editor-fold>//GEN-END:initComponents
    
    
    
    private void onEvidenceListAdd(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListAdd
        final Confirmed<Evidence> evidence = EvidencePanel.showCreateDialog(this);
        if(evidence.isPresent()) {
            knowledge.add(evidence.get());
        }
    }//GEN-LAST:event_onEvidenceListAdd
    
    private void onEvidenceListUp(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListUp
        final int[] indices = lEvidenceList.getSelectedIndices();
        ListModifications.moveDown(knowledge, indices);
        lEvidenceList.setSelectedIndices(indices);
    }//GEN-LAST:event_onEvidenceListUp
    
    private void onEvidenceListEdit(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListEdit
        final int[] indices = lEvidenceList.getSelectedIndices();
        if(indices.length <= 0) {
            JOptionPane.showMessageDialog(
                this,
                "Please select evidence to edit.",
                "No evidence to edit!",
                JOptionPane.WARNING_MESSAGE
            );
            return;
        }
        
        for(final int i : indices) {
            final Confirmed<Evidence> evidence = EvidencePanel.showEditDialog(this, knowledge.get(i));
            if(evidence.isPresent()) {
                knowledge.set(i, evidence.get());
            }
        }
    }//GEN-LAST:event_onEvidenceListEdit
    
    private void onEvidenceListDown(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListDown
        final int[] indices = lEvidenceList.getSelectedIndices();
        ListModifications.moveUp(knowledge, indices);
        lEvidenceList.setSelectedIndices(indices);
    }//GEN-LAST:event_onEvidenceListDown
    
    private void onEvidenceListRemove(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListRemove
        ListModifications.remove(knowledge, lEvidenceList.getSelectedIndices());
    }//GEN-LAST:event_onEvidenceListRemove
    
    private void onEvidenceListView(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListView
        final int[] indices = lEvidenceList.getSelectedIndices();
        for(final int i : indices) {
            EvidencePanel.showViewDialog(this, knowledge.get(i));
        }
    }//GEN-LAST:event_onEvidenceListView
    
    
    
    private void onLoad(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onLoad
        final JFileChooser chooser = new JFileChooser();
        if(chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            final File file = chooser.getSelectedFile();
            final List<Evidence> evidence;
            try(final ObjectInputStream in = new ObjectInputStream(
                    new BufferedInputStream(new FileInputStream(file)))) {
                evidence = (List<Evidence>)in.readObject();
                knowledge.clear(); //only after reading succeeded
                knowledge.addAll(evidence);
            } catch(final IOException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "IOException", JOptionPane.ERROR_MESSAGE);
            } catch(final ClassNotFoundException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "ClassNotFoundException", JOptionPane.ERROR_MESSAGE);
            }
        }
    }//GEN-LAST:event_onLoad
    
                            
    
    
    public static void main(final String args[]) {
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
            logger.log(java.util.logging.Level.SEVERE, null, ex);
        }
        //</editor-fold>
        
        java.awt.EventQueue.invokeLater(
                () -> new KnowledgeFrame().setVisible(true)
        );
    }
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btEvidenceListAdd;
    private javax.swing.JButton btEvidenceListDown;
    private javax.swing.JButton btEvidenceListEdit;
    private javax.swing.JButton btEvidenceListRemove;
    private javax.swing.JButton btEvidenceListUp;
    private javax.swing.JButton btEvidenceListView;
    private javax.swing.JList<Evidence> lEvidenceList;
    private javax.swing.JMenu mFile;
    private javax.swing.JMenuBar mbMenuBar;
    private javax.swing.JMenuItem miLoad;
    private javax.swing.JMenuItem miSave;
    private javax.swing.JPanel pEvidenceList;
    private javax.swing.JPanel pEvidenceListControls;
    private javax.swing.JPanel pKnowledge;
    private javax.swing.JSplitPane pMain;
    private javax.swing.JScrollPane spEvidenceList;
    private javax.swing.JScrollPane spKnowledge;
    private javax.swing.JTree tKnowledge;
    // End of variables declaration//GEN-END:variables

}
