package knowledge.matricula;

import betterswing.blobs.ImmutableFileBlob;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import knowledge.evidence.Evidence;
import knowledge.schema.Attribute;
import knowledge.schema.Schema;
import knowledge.schema.SchemaException;
import knowledge.schema.SchemaMigration;
import org.junit.Test;
import static org.junit.Assert.*;



public class MatriculaOnlineTest {

    private static final String OBJECT_TYPES = "type Person { Text forename }\n";

    private static final URI PAGE = URI.create(
            "https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-001/?pg=2");

    private static String entry(final String image) {
        return "/image/" + Base64.getUrlEncoder().encodeToString(image.getBytes(StandardCharsets.UTF_8)) + "/";
    }

    /** A viewer page listing its scans. */
    private static String html(final String... images) {
        final StringBuilder files = new StringBuilder();
        for(final String image : images) {
            files.append(files.length()==0 ? "" : ", ").append('"').append(entry(image)).append('"');
        }
        return "<html><script>var dv1 = new arc.imageview.MatriculaDocView(\"document\", "
                + "{\"labels\": [\"0001\", \"0002\"], \"files\": [" + files + "], \"zoom\": 1});</script></html>";
    }



    @Test
    public void addsTheEvidenceTypeIfMissing() throws SchemaException {
        assertNull("a new database", MatriculaOnline.problem(Schema.EMPTY));
        assertEquals(MatriculaOnline.EVIDENCE_TYPE_TEXT,
                MatriculaOnline.withEvidenceType(Schema.EMPTY).getEvidenceTypesText());

        final Schema schema = Schema.parse("type ChurchRecord { Text! parish }\n", OBJECT_TYPES);
        final Schema added = MatriculaOnline.withEvidenceType(schema);
        assertEquals("type ChurchRecord { Text! parish }\n\ntype MatriculaOnline { Text! url }\n",
                added.getEvidenceTypesText());
        assertEquals(schema.getObjectTypesText(), added.getObjectTypesText());
        assertEquals(new Attribute("url", "Text", true), added.getEvidenceType("MatriculaOnline").getAttribute("url"));
        assertNotNull("the others stay", added.getEvidenceType("ChurchRecord"));
        assertSame("once", added, MatriculaOnline.withEvidenceType(added));

        final Schema none = Schema.parse("", OBJECT_TYPES);
        assertEquals("type MatriculaOnline { Text! url }\n",
                MatriculaOnline.withEvidenceType(none).getEvidenceTypesText());
        final Schema unterminated = Schema.parse("type A { Text a } // no line end", OBJECT_TYPES);
        assertEquals(2, MatriculaOnline.withEvidenceType(unterminated).getEvidenceTypes().size());
    }

    @Test
    public void usesTheUsersEvidenceType() throws SchemaException {
        for(final String text : new String[]{
                "type MatriculaOnline { Text! url }",
                "type MatriculaOnline { Text url }",
                "type MatriculaOnline { Text book, Text! url, Date! seen }"}) {
            final Schema schema = Schema.parse(text, OBJECT_TYPES);
            assertNull(text, MatriculaOnline.problem(schema));
            assertSame(text, schema, MatriculaOnline.withEvidenceType(schema));
        }
        for(final String text : new String[]{
                "type MatriculaOnline { Text page }",
                "type MatriculaOnline { Date url }"}) {
            final String problem = MatriculaOnline.problem(Schema.parse(text, OBJECT_TYPES));
            assertNotNull(text, problem);
            assertEquals("The evidence type MatriculaOnline needs a text attribute \"url\" for the page's address.\n"
                    + "Add it in Knowledge › Edit schema.", problem);
        }
    }

    @Test
    public void evidenceFitsTheAddedType() {
        final Schema schema = MatriculaOnline.withEvidenceType(Schema.EMPTY);
        final Evidence evidence = MatriculaOnline.evidence(new ImmutableFileBlob("p.jpg", new byte[]{1}), PAGE);
        assertEquals("MatriculaOnline", evidence.getType());
        assertTrue(SchemaMigration.missing(schema, evidence).isEmpty());
        assertSame(evidence, SchemaMigration.conform(schema, evidence, null));
        assertEquals(PAGE.toString(), evidence.getValues().get("url"));
    }

    @Test
    public void parsesPages() {
        assertEquals(PAGE, MatriculaOnline.parsePage("  " + PAGE + "\n"));
        assertEquals(URI.create("http://DATA.matricula-online.eu/en/"),
                MatriculaOnline.parsePage("http://DATA.matricula-online.eu/en/"));
        for(final String text : new String[]{"https://www.matricula-online.eu/de/", "data.matricula-online.eu/x",
                "https://example.org/data.matricula-online.eu", "ftp://data.matricula-online.eu/", "Taufbuch S. 12"}) {
            try {
                MatriculaOnline.parsePage(text);
                fail(text);
            } catch(final IllegalArgumentException ex) {
                assertEquals("That's not the address of a Matricula Online page, it starts with "
                        + "https://data.matricula-online.eu/", ex.getMessage());
            }
        }
    }

    @Test
    public void findsTheScanOfThePage() throws IOException {
        final String html = html("http://hosted-images.matricula-online.eu/images/matricula/AT/1/01_0001.jpg",
                                 "http://hosted-images.matricula-online.eu/images/matricula/AT/1/01_0002%20b.jpg");
        assertEquals(URI.create("https://hosted-images.matricula-online.eu/images/matricula/AT/1/01_0002%20b.jpg"),
                MatriculaOnline.imageAddress(PAGE, html));
        assertEquals("first page without pg",
                URI.create("https://hosted-images.matricula-online.eu/images/matricula/AT/1/01_0001.jpg"),
                MatriculaOnline.imageAddress(URI.create("https://data.matricula-online.eu/x/"), html));
        assertEquals(13, MatriculaOnline.pg(URI.create("https://data.matricula-online.eu/x/?a=1&pg=13")));
    }

    /** @return what's downloaded of a local server answering that */
    private static byte[] download(final String answer) throws IOException {
        try(final ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            final Thread thread = new Thread(() -> {
                try(final Socket socket = server.accept()) {
                    while(socket.getInputStream().read() != '\n') { } //the request line
                    socket.getOutputStream().write(answer.getBytes(StandardCharsets.US_ASCII));
                    socket.shutdownOutput();
                    while(socket.getInputStream().read() != -1) { }
                } catch(final IOException ex) {
                    //the client is gone
                }
            });
            thread.setDaemon(true);
            thread.start();
            return MatriculaOnline.get(new URL("http", server.getInetAddress().getHostAddress(),
                    server.getLocalPort(), "/scan.jpg"));
        }
    }

    @Test
    public void refusesHalfAScan() throws IOException {
        final String head = "HTTP/1.1 200 OK\r\nConnection: close\r\n";
        assertEquals(4, download(head + "Content-Length: 4\r\n\r\nscan").length);
        assertEquals("length unknown", 4, download(head + "\r\nscan").length);
        try {
            download(head + "Content-Length: 100\r\n\r\nscan");
            fail();
        } catch(final IOException ex) {
            assertEquals("The download was cut off, try again", ex.getMessage());
        }
    }

    @Test
    public void explainsWhatsWrong() {
        try {
            MatriculaOnline.imageAddress(PAGE, "<html>no viewer</html>");
            fail();
        } catch(final IOException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().startsWith("Not a Matricula Online viewer page"));
        }
        try {
            MatriculaOnline.imageAddress(URI.create(PAGE + "0"), html("https://a/1.jpg"));
            fail();
        } catch(final IOException ex) {
            assertEquals("The register has 1 pages, there's no page 20", ex.getMessage());
        }
        try {
            MatriculaOnline.imageAddress(PAGE, "\"files\": [\"/a\", \"/image/!!/\"]");
            fail();
        } catch(final IOException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().startsWith("Unexpected scan entry"));
        }
    }
}
