package knowledge.evidence;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;
import knowledge.schema.Schema;
import knowledge.schema.SchemaMigration;



/**
 * Which evidence the evidence list shows: all, those of an evidence type,
 * those without type, or those missing required values.
 */
public final class EvidenceFilter implements Predicate<Evidence> {

    private enum Kind {
        ALL, OF_TYPE, WITHOUT_TYPE, INCOMPLETE
    }



    private final Kind kind;
    private final String type;
    private final Supplier<Schema> schema;

    private EvidenceFilter(final Kind kind, final String type, final Supplier<Schema> schema) {
        this.kind = kind;
        this.type = type;
        this.schema = schema;
    }



    public static EvidenceFilter all() {
        return new EvidenceFilter(Kind.ALL, null, null);
    }

    public static EvidenceFilter ofType(final String type) throws NullPointerException {
        return new EvidenceFilter(Kind.OF_TYPE, Objects.requireNonNull(type), null);
    }

    public static EvidenceFilter withoutType() {
        return new EvidenceFilter(Kind.WITHOUT_TYPE, null, null);
    }

    /**
     * @param schema the current schema, it says which attributes are required
     */
    public static EvidenceFilter incomplete(final Supplier<Schema> schema)
            throws NullPointerException {
        return new EvidenceFilter(Kind.INCOMPLETE, null, Objects.requireNonNull(schema));
    }



    /** @return whether all evidence passes */
    public boolean isAll() {
        return kind == Kind.ALL;
    }

    @Override
    public boolean test(final Evidence evidence) {
        switch(kind) {
            case OF_TYPE:
                return type.equals(evidence.getType());
            case WITHOUT_TYPE:
                return evidence.getType() == null;
            case INCOMPLETE:
                return !SchemaMigration.missing(schema.get(), evidence).isEmpty();
            case ALL:
            default:
                return true;
        }
    }



    @Override
    public int hashCode() {
        return Objects.hash(kind, type);
    }

    /** Same kind and type: the schema doesn't count. */
    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final EvidenceFilter other = (EvidenceFilter)obj;
        return kind==other.kind && Objects.equals(type, other.type);
    }

    @Override
    public String toString() {
        switch(kind) {
            case OF_TYPE:
                return type;
            case WITHOUT_TYPE:
                return "Without type";
            case INCOMPLETE:
                return "Missing required attributes";
            case ALL:
            default:
                return "All evidence";
        }
    }
}
