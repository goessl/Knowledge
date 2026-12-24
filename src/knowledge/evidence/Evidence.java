package knowledge.evidence;

import betterswing.blobs.ImmutableFileBlob;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;



/**
 * An image of a record, e.g. a church book's page, with its name, what it is (an
 * evidence type), the values it states about itself (of its type's attributes,
 * e.g. the page, and of its own ones) and the objects deduced from it.
 * <p>
 * Immutable. Values are String or LocalDate, missing ones are left out. The
 * id is stable across edits, so manual merge decisions survive them. New
 * evidence has a random id until the database assigns one.
 */
public final class Evidence {

    private final String id;
    private final String name;
    private final Image image;
    private final String type;
    private final Map<String, Object> values;
    private final Snippet snippet;



    /** New evidence of a file: its name and image, no type, no objects. */
    public Evidence(final ImmutableFileBlob file) throws NullPointerException {
        this(UUID.randomUUID().toString(), file.getFileName(), Image.of(file),
                null, Collections.<String, Object>emptyMap(), Snippet.EMPTY);
    }

    /**
     * @param name nullable
     * @param type its evidence type, null if it has none
     * @param values attribute name to value, null values are left out
     * @throws IllegalArgumentException if a value is neither String nor LocalDate
     */
    public Evidence(final String id, final String name, final Image image,
                    final String type, final Map<String, ?> values, final Snippet snippet)
            throws NullPointerException, IllegalArgumentException {
        this.id = Objects.requireNonNull(id);
        this.name = name;
        this.image = Objects.requireNonNull(image);
        this.type = type;
        final Map<String, Object> copy = new LinkedHashMap<>();
        for(final Map.Entry<String, ?> entry : values.entrySet()) {
            final Object value = entry.getValue();
            if(value == null) {
                continue;
            }
            if(!(value instanceof String || value instanceof LocalDate)) {
                throw new IllegalArgumentException("Unsupported value " + value);
            }
            copy.put(Objects.requireNonNull(entry.getKey()), value);
        }
        this.values = Collections.unmodifiableMap(copy);
        this.snippet = Objects.requireNonNull(snippet);
    }



    public String getId() {
        return id;
    }

    /** @return e.g. the file name, nullable */
    public String getName() {
        return name;
    }

    public Image getImage() {
        return image;
    }

    /** @return its evidence type, null if it has none */
    public String getType() {
        return type;
    }

    /** @return attribute name to value: its type's in their order, then its own */
    public Map<String, Object> getValues() {
        return values;
    }

    /** @return the objects deduced from it */
    public Snippet getSnippet() {
        return snippet;
    }

    /** @param id e.g. the one the database assigned on storing */
    public Evidence withId(final String id) throws NullPointerException {
        return new Evidence(id, name, image, type, values, snippet);
    }

    /** @param name nullable */
    public Evidence withName(final String name) {
        return new Evidence(id, name, image, type, values, snippet);
    }

    public Evidence withImage(final Image image) throws NullPointerException {
        return new Evidence(id, name, image, type, values, snippet);
    }

    /**
     * @param type nullable evidence type
     * @param values the values of its type's attributes and of its own
     */
    public Evidence withType(final String type, final Map<String, ?> values)
            throws NullPointerException, IllegalArgumentException {
        return new Evidence(id, name, image, type, values, snippet);
    }

    public Evidence withSnippet(final Snippet snippet) throws NullPointerException {
        return new Evidence(id, name, image, type, values, snippet);
    }



    @Override
    public int hashCode() {
        return Objects.hash(id, name, image, type, values, snippet);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Evidence other = (Evidence)obj;
        return id.equals(other.id)
                && Objects.equals(name, other.name)
                && image.equals(other.image)
                && Objects.equals(type, other.type)
                && values.equals(other.values)
                && snippet.equals(other.snippet);
    }

    @Override
    public String toString() {
        return Objects.toString(name, "<unnamed>");
    }
}
