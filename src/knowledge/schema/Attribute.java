package knowledge.schema;

import java.util.Objects;
import knowledge.evidence.Reference;



/**
 * An attribute of a {@link Type}: its name and what its values are, text, a
 * date or a reference to an object of a type. Values may be missing; only
 * attributes of evidence types can be required ({@code Text! parish}).
 * <p>
 * Immutable.
 */
public final class Attribute {

    private final String name;
    private final String valueType;
    private final Primitive primitive;
    private final boolean required;



    public Attribute(final String name, final String valueType)
            throws NullPointerException {
        this(name, valueType, false);
    }

    /**
     * @param valueType as written in the schema: a primitive's name or the
     *        name of the type referenced objects have
     * @param required whether a value has to be entered
     */
    public Attribute(final String name, final String valueType, final boolean required)
            throws NullPointerException {
        this.name = Objects.requireNonNull(name);
        this.valueType = Objects.requireNonNull(valueType);
        this.primitive = Primitive.of(valueType);
        this.required = required;
    }



    public String getName() {
        return name;
    }

    /** @return whether a value has to be entered, written as {@code Text!} */
    public boolean isRequired() {
        return required;
    }

    /**
     * @param value nullable value
     * @return whether the value counts as missing: null or blank text
     */
    public static boolean isMissing(final Object value) {
        return value==null || (value instanceof String && ((String)value).trim().isEmpty());
    }

    /**
     * @return as written in the schema: a primitive's name, or for
     *         references the type of the referenced objects
     */
    public String getValueType() {
        return valueType;
    }

    /** @return the primitive values are of, null for references */
    public Primitive getPrimitive() {
        return primitive;
    }

    public boolean isReference() {
        return primitive == null;
    }

    /**
     * @param value nullable value
     * @return whether the value fits the attribute
     */
    public boolean accepts(final Object value) {
        return value==null || (primitive!=null ? primitive.accepts(value) : value instanceof Reference);
    }



    /**
     * @return for the user, e.g. "forename", "birth → Event", "date (date)"
     *         or "page*" if required
     */
    public String describe() {
        return (isReference() ? name + " → " + valueType
                : primitive==Primitive.DATE ? name + " (date)"
                : name) + (required ? "*" : "");
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, valueType, required);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Attribute other = (Attribute)obj;
        return name.equals(other.name) && valueType.equals(other.valueType)
                && required==other.required;
    }

    /** @return as written in the schema, e.g. "Text! page" */
    @Override
    public String toString() {
        return valueType + (required ? "! " : " ") + name;
    }
}
