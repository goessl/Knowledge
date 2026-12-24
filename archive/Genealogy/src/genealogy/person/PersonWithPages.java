package genealogy.person;

import genealogy.matricula.Matricula;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;



public class PersonWithPages extends Person implements Serializable {
    //all types immutable
    private final Matricula taufindex, taufbuch;
    private final Matricula trauungsindex, trauungsbuch;
    private final Matricula sterbeindex, sterbebuch;
    
    
    
    public PersonWithPages() {
        this(new Person(),
            null, null, null, null, null, null
        );
    }
    
    public PersonWithPages(final PersonWithPages person)
            throws NullPointerException {
        this(
            Objects.requireNonNull(person),
            person.taufindex, person.taufbuch,
            person.trauungsindex, person.trauungsbuch,
            person.sterbeindex, person.sterbebuch
        );
    }
    
    public PersonWithPages(final Person person,
            final Matricula taufindex, final Matricula taufbuch,
            final Matricula trauungsindex, final Matricula trauungsbuch,
            final Matricula sterbeindex, final Matricula sterbebuch)
            throws NullPointerException {
        super(Objects.requireNonNull(person));
        this.taufindex = taufindex;
        this.taufbuch = taufbuch;
        this.trauungsindex = trauungsindex;
        this.trauungsbuch = trauungsbuch;
        this.sterbeindex = sterbeindex;
        this.sterbebuch = sterbebuch;
    }
    
    public PersonWithPages(final String forename, final String surname,
            final LocalDate birthdate, final LocalDate deathdate,
            final String birthplace, final String deathplace,
            final String notes,
            final Matricula taufindex, final Matricula taufbuch,
            final Matricula trauungsindex, final Matricula trauungsbuch,
            final Matricula sterbeindex, final Matricula sterbebuch)
            throws IllegalArgumentException {
        super(forename, surname, birthdate, deathdate, birthplace, deathplace, notes);
        this.taufindex = taufindex;
        this.taufbuch = taufbuch;
        this.trauungsindex = trauungsindex;
        this.trauungsbuch = trauungsbuch;
        this.sterbeindex = sterbeindex;
        this.sterbebuch = sterbebuch;
    }
    
    
    
    public Matricula getTaufindex() { return taufindex; }
    public Matricula getTaufbuch() { return taufbuch; }
    public Matricula getTrauungsindex() { return trauungsindex; }
    public Matricula getTrauungsbuch() { return trauungsbuch; }
    public Matricula getSterbeindex() { return sterbeindex; }
    public Matricula getSterbebuch() { return sterbebuch; }
    
    
    
    @Override
    public int hashCode() {
        return Objects.hash(
            super.hashCode(),
            taufindex, taufbuch,
            trauungsindex, trauungsbuch,
            sterbeindex, sterbebuch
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
        final PersonWithPages other = (PersonWithPages)obj;
        return super.equals(obj)
            && Objects.equals(taufindex, other.taufindex)
            && Objects.equals(taufbuch, other.taufbuch)
            && Objects.equals(trauungsindex, other.trauungsindex)
            && Objects.equals(trauungsbuch, other.trauungsbuch)
            && Objects.equals(sterbeindex, other.sterbeindex)
            && Objects.equals(sterbebuch, other.sterbebuch);
    }
}
