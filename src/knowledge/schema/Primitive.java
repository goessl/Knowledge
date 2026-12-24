package knowledge.schema;

import java.time.LocalDate;



/**
 * What attribute values are besides references: text or dates. Named as the
 * user sees them, also in the schema.
 */
public enum Primitive {
    TEXT("Text", String.class),
    DATE("Date", LocalDate.class);



    private final String name;
    private final Class<?> javaType;

    private Primitive(final String name, final Class<?> javaType) {
        this.name = name;
        this.javaType = javaType;
    }



    /**
     * @param name nullable value type as written in the schema
     * @return the primitive, null if the name is none
     */
    public static Primitive of(final String name) {
        for(final Primitive primitive : values()) {
            if(primitive.name.equals(name)) {
                return primitive;
            }
        }
        return null;
    }

    /**
     * @param value nullable value
     * @return the primitive of a String or LocalDate, null for anything else
     */
    public static Primitive ofValue(final Object value) {
        for(final Primitive primitive : values()) {
            if(primitive.javaType.isInstance(value)) {
                return primitive;
            }
        }
        return null;
    }

    /**
     * @param value nullable value
     * @return whether the value may be stored in an attribute of this primitive
     */
    public boolean accepts(final Object value) {
        return value==null || javaType.isInstance(value);
    }

    /** @return the name, e.g. "Text" */
    @Override
    public String toString() {
        return name;
    }
}
