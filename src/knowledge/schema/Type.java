package knowledge.schema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;



/**
 * A type of the schema: its name and attributes, e.g.
 * {@code type Person { Text forename, Text surname, Event birth }}. Object
 * types are templates for objects, evidence types say what evidence is.
 * <p>
 * Immutable.
 */
public final class Type {

    private final String name;
    private final List<Attribute> attributes;



    public Type(final String name, final List<Attribute> attributes)
            throws NullPointerException {
        this.name = Objects.requireNonNull(name);
        Objects.requireNonNull(attributes).forEach(Objects::requireNonNull);
        this.attributes = Collections.unmodifiableList(new ArrayList<>(attributes));
    }



    public String getName() {
        return name;
    }

    public List<Attribute> getAttributes() {
        return attributes;
    }

    /**
     * @param name nullable attribute name
     * @return the attribute, null if there is none
     */
    public Attribute getAttribute(final String name) {
        for(final Attribute attribute : attributes) {
            if(attribute.getName().equals(name)) {
                return attribute;
            }
        }
        return null;
    }

    /**
     * @param values attribute name to value
     * @return the required attributes without a value
     */
    public List<Attribute> getMissing(final Map<String, ?> values) {
        final List<Attribute> missing = new ArrayList<>();
        for(final Attribute attribute : attributes) {
            if(attribute.isRequired() && Attribute.isMissing(values.get(attribute.getName()))) {
                missing.add(attribute);
            }
        }
        return missing;
    }



    /**
     * @return for the user, e.g. "Person: forename, birth → Event", required
     *         attributes marked with *
     */
    public String describe() {
        final StringJoiner joiner = new StringJoiner(", ", name + ": ", "");
        joiner.setEmptyValue(name + ": no attributes");
        attributes.forEach(attribute -> joiner.add(attribute.describe()));
        return joiner.toString();
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, attributes);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Type other = (Type)obj;
        return name.equals(other.name) && attributes.equals(other.attributes);
    }

    /** @return as written in the schema, on one line */
    @Override
    public String toString() {
        final StringJoiner joiner = new StringJoiner(", ",
                SchemaParser.TYPE_KEYWORD + " " + name + " { ", " }");
        joiner.setEmptyValue(SchemaParser.TYPE_KEYWORD + " " + name + " { }");
        attributes.forEach(attribute -> joiner.add(attribute.toString()));
        return joiner.toString();
    }
}
