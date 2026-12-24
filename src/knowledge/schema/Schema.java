package knowledge.schema;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;



/**
 * The types all evidence is described with:
 * <ul>
 * <li>evidence types say what evidence is, e.g. a church record and where
 *     it's kept; each evidence has one or none, and may have attributes of
 *     its own</li>
 * <li>object types are templates for what evidence states, e.g. persons and
 *     events: a new object of a type starts with its attributes, but objects
 *     may have any type and any attributes</li>
 * </ul>
 * Immutable. Stored as text, see {@link #write}, and saved as one text with
 * both kinds of types, see {@link #toText}.
 */
public final class Schema {

    /** No types, as in a new database. */
    public static final Schema EMPTY = new Schema("", Collections.<Type>emptyList(),
                                                  "", Collections.<Type>emptyList());

    /** What {@link #isTypeName} and {@link #isAttributeName} accept, for the user. */
    public static final String NAME_RULE =
            "Names consist of letters, digits and _, not starting with a digit,\n"
            + "e.g. Occupation or birthPlace. Types can't be named Text, Date or type.";



    private final String evidenceText, objectText;
    private final List<Type> evidenceTypes, objectTypes;
    private final Map<String, Type> evidenceTypesByName = new LinkedHashMap<>();
    private final Map<String, Type> objectTypesByName = new LinkedHashMap<>();

    private Schema(final String evidenceText, final List<Type> evidenceTypes,
                   final String objectText, final List<Type> objectTypes) {
        this.evidenceText = evidenceText;
        this.objectText = objectText;
        this.evidenceTypes = Collections.unmodifiableList(evidenceTypes);
        this.objectTypes = Collections.unmodifiableList(objectTypes);
        evidenceTypes.forEach(type -> evidenceTypesByName.put(type.getName(), type));
        objectTypes.forEach(type -> objectTypesByName.put(type.getName(), type));
    }



    /**
     * @param objectText the object types; there are no evidence types
     */
    public static Schema parse(final String objectText)
            throws NullPointerException, SchemaException {
        return parse("", objectText);
    }

    /**
     * @throws SchemaException if a text is invalid: parse them one by one to
     *         know which
     */
    public static Schema parse(final String evidenceText, final String objectText)
            throws NullPointerException, SchemaException {
        return new Schema(
                evidenceText, SchemaParser.parse(Objects.requireNonNull(evidenceText), true),
                objectText, SchemaParser.parse(Objects.requireNonNull(objectText), false));
    }

    /**
     * @throws SchemaException if they aren't valid, e.g. an attribute refers
     *         to a type that isn't there
     */
    public static Schema of(final List<Type> evidenceTypes, final List<Type> objectTypes)
            throws NullPointerException, SchemaException {
        return parse(write(evidenceTypes), write(objectTypes));
    }

    /** @return the types as schema text: one per line, long ones on several */
    public static String write(final List<Type> types) {
        final StringBuilder text = new StringBuilder();
        for(final Type type : types) {
            final String line = type.toString();
            if(line.length() <= 80) {
                text.append(line).append('\n');
            } else {
                final StringJoiner attributes = new StringJoiner(",\n    ",
                        SchemaParser.TYPE_KEYWORD + " " + type.getName() + " {\n    ", "\n}\n");
                type.getAttributes().forEach(attribute -> attributes.add(attribute.toString()));
                text.append(attributes);
            }
        }
        return text.toString();
    }

    /**
     * @param text both kinds of types, as {@link #toText} writes them
     * @throws SchemaException if it's invalid
     */
    public static Schema parseText(final String text) throws NullPointerException, SchemaException {
        return of(SchemaParser.parseMarked(text, true), SchemaParser.parseMarked(text, false));
    }

    /**
     * @return the schema as one text, e.g. for a file: object types as stored,
     *         evidence types marked
     *         {@code evidence type MatriculaOnline { Text! url }}
     */
    public String toText() {
        final StringBuilder text = new StringBuilder();
        for(final Type type : evidenceTypes) {
            text.append(SchemaParser.EVIDENCE_KEYWORD).append(' ').append(write(Collections.singletonList(type)));
        }
        if(!evidenceTypes.isEmpty() && !objectTypes.isEmpty()) {
            text.append('\n');
        }
        return text.append(write(objectTypes)).toString();
    }

    /** @return whether it has no types */
    public boolean isEmpty() {
        return evidenceTypes.isEmpty() && objectTypes.isEmpty();
    }



    /** @return the evidence types as stored */
    public String getEvidenceTypesText() {
        return evidenceText;
    }

    /** @return the object types as stored */
    public String getObjectTypesText() {
        return objectText;
    }

    public List<Type> getEvidenceTypes() {
        return evidenceTypes;
    }

    /**
     * @param name nullable type name
     * @return the evidence type, null if there is none
     */
    public Type getEvidenceType(final String name) {
        return evidenceTypesByName.get(name);
    }

    public List<Type> getObjectTypes() {
        return objectTypes;
    }

    /**
     * @param name nullable type name
     * @return the object type, null if there is none
     */
    public Type getObjectType(final String name) {
        return objectTypesByName.get(name);
    }

    /**
     * @param type type of an object
     * @param attributes the object's attributes
     * @return the attributes, those of its object type first and in its
     *         order, then the others in their order
     */
    public List<String> inTypeOrder(final String type, final Collection<String> attributes) {
        final List<String> result = new ArrayList<>(attributes.size());
        final Type objectType = objectTypesByName.get(type);
        if(objectType != null) {
            for(final Attribute attribute : objectType.getAttributes()) {
                if(attributes.contains(attribute.getName())) {
                    result.add(attribute.getName());
                }
            }
        }
        for(final String attribute : attributes) {
            if(!result.contains(attribute)) {
                result.add(attribute);
            }
        }
        return result;
    }



    /**
     * @param name nullable name
     * @return whether it can name an attribute: written like a Java
     *         identifier
     */
    public static boolean isAttributeName(final String name) {
        if(name==null || name.isEmpty() || !Character.isJavaIdentifierStart(name.charAt(0))) {
            return false;
        }
        for(int i=1; i<name.length(); ++i) {
            if(!Character.isJavaIdentifierPart(name.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * @param name nullable name
     * @return whether it can name a type: an attribute name that isn't a
     *         primitive or the keyword of the schema
     */
    public static boolean isTypeName(final String name) {
        return isAttributeName(name) && Primitive.of(name)==null
                && !SchemaParser.TYPE_KEYWORD.equals(name);
    }



    @Override
    public int hashCode() {
        return Objects.hash(evidenceText, objectText);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Schema other = (Schema)obj;
        return evidenceText.equals(other.evidenceText) && objectText.equals(other.objectText);
    }

    @Override
    public String toString() {
        return toText();
    }
}
