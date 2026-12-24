package genealogy;

import betterswing.editor.Confirmed;
import genealogy.person.Person;
import genealogy.person.PersonPanel;
import javax.swing.SwingUtilities;

public class TestPersonDialog {
    public static void main(final String[] args) {
        SwingUtilities.invokeLater(() -> {
            
            final Confirmed<Person> created = PersonPanel.showCreateDialog(null);
            if(!created.isPresent()) {
                System.out.println("Cancelled!");
                return;
            }
            
            final Confirmed<Person> edited = PersonPanel.showEditDialog(null, created.get());
            if(!edited.isPresent()) {
                System.out.println("Cancelled!");
                return;
            }
            
            PersonPanel.showViewDialog(null, edited.get());
        });
    }
}
