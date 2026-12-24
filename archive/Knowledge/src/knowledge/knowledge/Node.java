package knowledge.knowledge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;



public class Node {
    private final Node parent;
    private final String name;
    private final Set<String> values = new HashSet<>();
    private final Set<Node> children = new HashSet<>();
    private final Set<Node> links = new HashSet<>();
    
    public Node(final Node parent, final String name) {
        this.parent = parent;
        this.name = name;
    }
    
    
    public Node getParent() {
        return parent;
    }
    
    public String getName() {
        return name;
    }
    
    //access for knowledge class
    protected Set<String> getValues() {
        return values;
    }
    
    protected Set<Node> getChildren() {
        return children;
    }
    
    protected Set<Node> getLinks() {
        return links;
    }
    
    
    public String[] getPath() {
        final List<String> path = new ArrayList<>();
        Node node = this;
        while(node != null) {
            path.add(0, node.getName());
            node = node.getParent();
        }
        return path.toArray(new String[path.size()]);
    }
    
    
    public Node addChild(final String name) {
        for(final Node child : children) {
            if(Objects.equals(child.name, name)) {
                return child;
            }
        }
        final Node child = new Node(this, name);
        children.add(child);
        return child;
    }
    
    public void addValue(final String value) {
        values.add(value);
    }
    
    public void addLink(final Node to) {
        links.add(to);
    }
}
