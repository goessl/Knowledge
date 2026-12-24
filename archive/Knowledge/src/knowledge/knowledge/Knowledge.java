package knowledge.knowledge;

import betterswing.collections.ArrayListModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeModel;
import knowledge.attributes.Attribute;
import knowledge.attributes.Attribute.Assignment;
import knowledge.attributes.Attribute.Existence;
import knowledge.attributes.Attribute.Link;
import knowledge.attributes.Attribute.Visitor;
import knowledge.evidence.Evidence;



public class Knowledge extends ArrayListModel<Evidence> {
    
    public static Node addPath(final Node root, final String[] path) {
        Node node = root;
        if(path != null) {
            for(final String segment : path) {
                node = node.addChild(segment);
            }
        }
        return node;
    }
    
    public Node knowledge() {
        final Node root = new Node(null, "Knowledge");
        
        final Visitor<Void> visitor = new Visitor<Void>() {
            @Override
            public Void apply(final Existence existence) {
                addPath(root, existence.getPath());
                return null;
            }

            @Override
            public Void apply(final Assignment assignment) {
                final String[] path = assignment.getKey();
                final Node node = addPath(root, path);
                node.addValue(assignment.getValue());
                return null;
            }

            @Override
            public Void apply(final Link link) {
                final Node from = addPath(root, link.getFrom());
                final Node to = addPath(root, link.getTo());
                from.addLink(to);
                return null;
            }
        };
        
        for(final Evidence evidence : this) {
            for(final Attribute attribute : evidence.getAttributes()) {
                attribute.accept(visitor);
            }
        }
        
        return root;
    }
    
    public TreeModel knowledgeTree() {
        return new DefaultTreeModel(treeNode(knowledge()));
    }
    
    private static DefaultMutableTreeNode treeNode(final Node node) {
        final DefaultMutableTreeNode tree =
                new DefaultMutableTreeNode(node.getName());
        for(final String value : node.getValues()) {
            tree.add(new DefaultMutableTreeNode("= " + value, false));
        }
        for(final Node link : node.getLinks()) {
            tree.add(new DefaultMutableTreeNode("> " + link.getName(), false));
        }
        for(final Node child : node.getChildren()) {
            tree.add(treeNode(child));
        }
        return tree;
    }
}
