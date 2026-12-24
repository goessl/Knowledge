package knowledge.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import knowledge.evidence.Describer;
import knowledge.evidence.Evidence;



/**
 * A value of an attribute of an {@link Entity} with the evidence stating it.
 */
public final class StatedValue {

    private final Object value;
    private final List<Evidence> evidence = new ArrayList<>();



    StatedValue(final Object value) {
        this.value = value;
    }

    void addEvidence(final Evidence stating) {
        if(!evidence.contains(stating)) {
            evidence.add(stating);
        }
    }



    /**
     * @return the value as written in the first evidence stating it
     */
    public Object getValue() {
        return value;
    }

    /** @return the evidence stating it, in evidence order */
    public List<Evidence> getEvidence() {
        return Collections.unmodifiableList(evidence);
    }

    @Override
    public String toString() {
        return Describer.formatValue(value);
    }
}
