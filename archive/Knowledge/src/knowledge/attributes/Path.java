package knowledge.attributes;

import java.util.Arrays;
import java.util.StringJoiner;
import java.util.regex.Pattern;
import static knowledge.attributes.Attribute.NULL_IDENTIFIER;



public class Path {
    public static final String PATH_DELIMITER = "/";
    
    
    private final String[] path;
    
    public Path() {
        this(null);
    }
    
    public Path(final String[] path) {
        this.path = path!=null ? Arrays.copyOf(path, path.length) : null;
    }
    
    
    public static Path of(final String string) {
        if(string != null) {
            //-1 keeps trailing empties
            return new Path(
                    string.split(Pattern.quote(PATH_DELIMITER), -1)
            );
        } else {
            return new Path(null);
        }
    }
    
    
    public String[] getPath() {
        return path;
    }
    
    
    @Override
    public int hashCode() {
        return Arrays.hashCode(path);
    }
    
    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj == null) {
            return false;
        }
        if (getClass() != obj.getClass()) {
            return false;
        }
        final Path other = (Path)obj;
        return Arrays.equals(this.path, other.path);
    }
    
    @Override
    public String toString() {
        if(path != null) {
            final StringJoiner joiner = new StringJoiner(PATH_DELIMITER);
            for(final String segment : path) {
                joiner.add(segment!=null ? segment : NULL_IDENTIFIER);
            }
            return joiner.toString();
        } else {
            return NULL_IDENTIFIER;
        }
    }
}
