package knowledge.attributes;

import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.EditorDialog;
import betterswing.editor.InvalidInputException;
import java.awt.Component;
import javax.swing.JPanel;
import knowledge.attributes.Attribute.Assignment;
import knowledge.attributes.Attribute.Existence;
import knowledge.attributes.Attribute.Link;
import knowledge.attributes.Attribute.Visitor;

public class AttributePanel extends JPanel
        implements EditorComponent<Attribute> {
    
    
    
    public static Confirmed<Attribute>
        showCreateDialog(final Component parent) {
        return EditorDialog.showCreateDialog(parent, "Create attribute",
                new AttributePanel());
    }
    
    public static Confirmed<Attribute>
        showEditDialog(final Component parent, final Attribute initial) {
        return EditorDialog.showEditDialog(parent, "Edit attribute",
                new AttributePanel(initial));
    }
    
    public static void
        showViewDialog(final Component parent, final Attribute value) {
        EditorDialog.showViewDialog(parent, "View attribute",
                new AttributePanel(value));
    }
    
    
    
    public AttributePanel() {
        this(null);
    }
    
    public AttributePanel(final Attribute attribute) {
        initComponents();
        set(attribute);
    }
    
    
    
    @Override
    public void setEnabled(final boolean enabled) {
        super.setEnabled(enabled);
        pMain.setEnabled(enabled);
        tfPath.setEnabled(enabled);
        tfKey.setEnabled(enabled);
        tfValue.setEnabled(enabled);
        tfFrom.setEnabled(enabled);
        tfTo.setEnabled(enabled);
    }
    
    @Override
    public void setEditable(final boolean editable) {
        tfPath.setEditable(editable);
        tfKey.setEditable(editable);
        tfValue.setEditable(editable);
        tfFrom.setEditable(editable);
        tfTo.setEditable(editable);
    }
    
    @Override
    public void set(final Attribute element) {
        tfPath.set(null);
        tfKey.set(null);
        tfValue.set(null);
        tfFrom.set(null);
        tfTo.set(null);
        
        if(element != null) {
            element.accept(new Visitor<Void>() {
                @Override
                public Void apply(final Existence existence) {
                    pMain.setSelectedIndex(0);
                    tfPath.set(existence.getPath());
                    return null;
                }
                
                @Override
                public Void apply(final Assignment assignment) {
                    pMain.setSelectedIndex(1);
                    tfKey.set(assignment.getKey());
                    tfValue.set(assignment.getValue());
                    return null;
                }
                
                @Override
                public Void apply(final Link link) {
                    pMain.setSelectedIndex(2);
                    tfKey.set(link.getFrom());
                    tfTo.set(link.getTo());
                    return null;
                }
            });
        }
    }
    
    @Override
    public Attribute get() throws InvalidInputException {
        switch(pMain.getSelectedIndex()) {
            case 0:
                return new Existence(tfPath.get());
            case 1:
                return new Assignment(tfKey.get(), tfValue.get());
            case 2:
                return new Link(tfFrom.get(), tfTo.get());
            default:
                throw new InvalidInputException("Illegal tab index encountered!", pMain, null);
        }
    }
    
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        pMain = new javax.swing.JTabbedPane();
        pExistence = new javax.swing.JPanel();
        tfPath = new knowledge.attributes.PathPanel();
        pAssignment = new javax.swing.JPanel();
        tfKey = new knowledge.attributes.PathPanel();
        tfValue = new betterswing.text.NullableTextField();
        pLink = new javax.swing.JPanel();
        tfFrom = new knowledge.attributes.PathPanel();
        tfTo = new knowledge.attributes.PathPanel();

        setLayout(new java.awt.BorderLayout());

        pExistence.setLayout(new java.awt.BorderLayout());
        pExistence.add(tfPath, java.awt.BorderLayout.CENTER);

        pMain.addTab("Exitence", pExistence);

        pAssignment.setLayout(new java.awt.GridLayout(1, 0));
        pAssignment.add(tfKey);
        pAssignment.add(tfValue);

        pMain.addTab("Assignment", pAssignment);

        pLink.setLayout(new java.awt.GridLayout(1, 0));
        pLink.add(tfFrom);
        pLink.add(tfTo);

        pMain.addTab("Link", pLink);

        add(pMain, java.awt.BorderLayout.CENTER);
        pMain.getAccessibleContext().setAccessibleName("Existence");
    }// </editor-fold>//GEN-END:initComponents
    
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel pAssignment;
    private javax.swing.JPanel pExistence;
    private javax.swing.JPanel pLink;
    private javax.swing.JTabbedPane pMain;
    private knowledge.attributes.PathPanel tfFrom;
    private knowledge.attributes.PathPanel tfKey;
    private knowledge.attributes.PathPanel tfPath;
    private knowledge.attributes.PathPanel tfTo;
    private betterswing.text.NullableTextField tfValue;
    // End of variables declaration//GEN-END:variables
}
