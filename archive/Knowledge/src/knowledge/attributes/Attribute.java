package knowledge.attributes;

import java.io.Serializable;
import java.util.Arrays;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.regex.Pattern;



public abstract class Attribute implements Serializable {
    public static final String PATH_DELIMITER = "/";
    public static final String ASSIGNMENT_DELIMITER = "=";
    public static final String LINK_DELIMITER = ">";
    public static final String NULL_IDENTIFIER = "<null>";
    
    
    
    private static String[] path(final String s) {
        //-1 keeps trailing empties
        return s.split(Pattern.quote(PATH_DELIMITER), -1);
    }
    
    //only entry point
    public static Attribute of(final String s)
            throws NullPointerException, IllegalArgumentException {
        Objects.requireNonNull(s);
        
        final int eq = s.indexOf(ASSIGNMENT_DELIMITER);
        final int gt = s.indexOf(LINK_DELIMITER);
        if(eq>=0 && gt>=0 //both delimiters
                || eq>=0 && s.indexOf(ASSIGNMENT_DELIMITER, eq+1)>=0 //'=' twice
                || gt>=0 && s.indexOf(LINK_DELIMITER, gt+1)>=0) { //'>' twice
            throw new IllegalArgumentException("Ambiguous attribute: \"" + s + "\"!");
        }
        
        if(eq >= 0) {
            return new Assignment(path(s.substring(0, eq)), s.substring(eq+1));
        } else if(gt >= 0) {
            return new Link(path(s.substring(0, gt)), path(s.substring(gt+1)));
        } else {
            return new Existence(path(s));
        }
    }
    
    
    
    private final String string;
    
    private Attribute(final String string) {
        this.string = string;
    }
    
    public abstract <T> T accept(Visitor<T> visitor);
    
    public static interface Visitor<T> {
        T apply(Existence existence);
        T apply(Assignment assignment);
        T apply(Link link);
    }
    
    @Override
    public String toString() {
        return string;
    }
    
    
    public static String pathToString(final String[] path) {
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
    
    
    public static final class Existence extends Attribute {
        private final String[] path;
        
        public Existence(final String[] path) {
            super(pathToString(path));
            this.path = path;
        }
        
        
        public String[] getPath() {
            return path!=null ? Arrays.copyOf(path, path.length) : null;
        }
        
        
        @Override
        public <T> T accept(final Visitor<T> visitor) {
            return visitor.apply(this);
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
            if(getClass() != obj.getClass()) {
                return false;
            }
            final Existence other = (Existence)obj;
            return Arrays.equals(this.path, other.path);
        }
    }
    
    public static final class Assignment extends Attribute {
        private final String[] key;
        private final String value;
        
        public Assignment(final String[] key, final String value) {
            super(pathToString(key) + ASSIGNMENT_DELIMITER
                    + (value!=null ? value : NULL_IDENTIFIER));
            this.key = key;
            this.value = value;
        }
        
        
        public String[] getKey() {
            return key!=null ? Arrays.copyOf(key, key.length) : null;
        }
        
        public String getValue() {
            return value;
        }
        
        
        @Override
        public <T> T accept(final Visitor<T> visitor) {
            return visitor.apply(this);
        }
        
        
        @Override
        public int hashCode() {
            return Objects.hash(
                Arrays.hashCode(key),
                Objects.hashCode(value)
            );
        }
        
        @Override
        public boolean equals(final Object obj) {
            if(this == obj) {
                return true;
            }
            if(obj == null) {
                return false;
            }
            if(getClass() != obj.getClass()) {
                return false;
            }
            final Assignment other = (Assignment)obj;
            return Arrays.equals(this.key, other.key)
                    && Objects.equals(this.value, other.value);
        }
    }
    
    
    
    public static final class Link extends Attribute {
        private final String[] from, to;
        
        public Link(final String[] from, final String[] to) {
            super(pathToString(from) + LINK_DELIMITER + pathToString(to));
            this.from = from;
            this.to = to;
        }
        
        
        public String[] getFrom() {
            return from!=null ? Arrays.copyOf(from, from.length) : null;
        }
        
        public String[] getTo() {
            return to!=null ? Arrays.copyOf(to, to.length) : null;
        }
        
        
        @Override
        public <T> T accept(final Visitor<T> visitor) {
            return visitor.apply(this);
        }
        
        
        @Override
        public int hashCode() {
            return Objects.hash(
                Arrays.hashCode(from),
                Arrays.hashCode(to)
            );
        }
        
        @Override
        public boolean equals(final Object obj) {
            if(this == obj) {
                return true;
            }
            if(obj == null) {
                return false;
            }
            if(getClass() != obj.getClass()) {
                return false;
            }
            final Link other = (Link)obj;
            return Arrays.equals(this.from, other.from)
                    && Arrays.equals(this.to, other.to);
        }
    }
}
