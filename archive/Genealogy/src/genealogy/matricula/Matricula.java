package genealogy.matricula;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.Objects;



public class Matricula {
    private final String url, filename;
    private final byte[] data;
    
    
    
    public Matricula(final Matricula matricula) throws NullPointerException {
        Objects.requireNonNull(matricula);
        url = matricula.url;
        filename = matricula.filename;
        data = matricula.data;
    }
    
    public Matricula(final String url, final String filename, final byte[] data) throws NullPointerException {
        this.url = Objects.requireNonNull(url);
        this.filename = Objects.requireNonNull(filename);
        this.data = Arrays.copyOf(data, data.length);
    }
    
    
    
    
    public String getUrl() {
        return url;
    }
    
    public String getFilename() {
        return filename;
    }
    
    public int size() {
        return data.length;
    }
    
    public byte[] getData() {
        return Arrays.copyOf(data, data.length);
    }
    
    public ByteArrayInputStream getStream() {
        return new ByteArrayInputStream(data);
    }
    
    
    
    @Override
    public int hashCode() {
        return Objects.hash(url, filename, Arrays.hashCode(data));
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
        final Matricula other = (Matricula)obj;
        return Objects.equals(url, other.url)
            && Objects.equals(filename, other.filename)
            && Arrays.equals(data, other.data);
    }
}
