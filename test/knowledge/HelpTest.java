package knowledge;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;
import static org.junit.Assert.*;

public class HelpTest {

    @Test
    public void everyTopicHasItsSection() {
        final String text = Help.text();
        for(final Help.Topic topic : Help.Topic.values()) {
            assertTrue(topic.name(), text.contains("<a name=\"" + topic.getAnchor() + "\">"));
        }
    }

    @Test
    public void everyLinkHasItsSection() {
        final String text = Help.text();
        final Matcher link = Pattern.compile("href=\"#([^\"]*)\"").matcher(text);
        int links = 0;
        while(link.find()) {
            assertTrue(link.group(1), text.contains("<a name=\"" + link.group(1) + "\">"));
            ++links;
        }
        assertTrue(links > 0);
    }
}
