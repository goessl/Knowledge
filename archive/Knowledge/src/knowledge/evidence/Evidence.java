package knowledge.evidence;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import knowledge.attributes.Attribute;
import knowledge.blobs.FileBlob;



public class Evidence extends FileBlob {
    //deep non null
    private final List<Attribute> attributes;
    
    
    
    //copy
    public Evidence(final Evidence evidence) throws NullPointerException {
        this(evidence, evidence.attributes);
    }
    
    //raw
    public Evidence(final FileBlob blob) throws NullPointerException {
        this(blob, Collections.<Attribute>emptyList());
    }
    
    public Evidence(final FileBlob blob, final List<Attribute> attributes)
            throws NullPointerException {
        super(blob);
        Objects.requireNonNull(attributes).forEach(Objects::requireNonNull);
        this.attributes =
                Collections.unmodifiableList(new ArrayList<>(attributes));
    }
    
    
    
    public List<Attribute> getAttributes() {
        return attributes;
    }
    
    
    
    @Override
    public int hashCode() {
        return Arrays.hashCode(new int[]{
            super.hashCode(),
            Objects.hashCode(attributes)
        });
    }
    
    @Override
    public boolean equals(final Object obj) {
        return super.equals(obj)
                && Objects.equals(attributes, ((Evidence)obj).attributes);
    }
}
