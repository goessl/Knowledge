package knowledge.db;

import betterswing.editor.InvalidInputException;
import org.junit.Test;
import static org.junit.Assert.*;



public class DatabaseWizardTest {

    @Test
    public void onlyTheEndingsOfADatabaseAreCut() {
        assertEquals("C:\\data\\family", DatabaseWizard.withoutExtension("C:\\data\\family.script"));
        assertEquals("/data/family", DatabaseWizard.withoutExtension("/data/family.properties"));
        for(final String name : new String[]{"family", "St. Georgen", "family.2024", "C:\\my.data\\family"}) {
            assertEquals(name, DatabaseWizard.withoutExtension(name));
        }
    }

    @Test
    public void aFileHasToBeChosen() {
        final OpenDatabasePanel open = new OpenDatabasePanel();
        final CreateDatabasePanel create = new CreateDatabasePanel();
        assertFalse("nothing entered yet", open.isDirty() || create.isDirty());
        try {
            open.get();
            fail();
        } catch(final InvalidInputException ex) {
            assertEquals("Choose a file.", ex.getMessage());
        }
        try {
            create.get();
            fail("not in memory, where it would be lost");
        } catch(final InvalidInputException ex) {
            assertEquals("Choose a file.", ex.getMessage());
        }
    }

    @Test
    public void showsWhatsSet() throws InvalidInputException {
        final DatabaseWizard wizard = new DatabaseWizard();
        final ConnectionSettings settings = new ConnectionSettings(
                "jdbc:hsqldb:file:C:\\data\\St. Georgen;ifexists=true;shutdown=true", "SA", "");
        wizard.set(settings);
        assertEquals(settings, wizard.get());
        assertFalse(wizard.isDirty());
    }
}
