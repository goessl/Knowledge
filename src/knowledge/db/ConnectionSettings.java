package knowledge.db;

import betterswing.wizards.Credentials;
import java.util.Objects;



public class ConnectionSettings {
    private final String url, username, password;
    
    
    
    public ConnectionSettings(final String url, final Credentials credentials) {
        this(
                url,
                credentials!=null ? credentials.getUsername() : null,
                credentials!=null ? credentials.getPassword() : null
        );
    }
    
    public ConnectionSettings(final String url, final String username, final String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }
    
    
    
    public String getUrl() {
        return url;
    }
    
    public String getUsername() {
        return username;
    }
    
    public String getPassword() {
        return password;
    }
    
    
    
    @Override
    public int hashCode() {
        return Objects.hash(url, username, password);
    }
    
    @Override
    public boolean equals(Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final ConnectionSettings other = (ConnectionSettings)obj;
        return Objects.equals(this.url, other.url)
            && Objects.equals(this.username, other.username)
            && Objects.equals(this.password, other.password);
    }
}
