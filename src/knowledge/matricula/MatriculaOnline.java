package knowledge.matricula;

import betterswing.blobs.ImmutableFileBlob;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import knowledge.evidence.Evidence;
import knowledge.schema.Type;
import knowledge.schema.Attribute;
import knowledge.schema.Primitive;
import knowledge.schema.Schema;
import knowledge.schema.SchemaException;



/**
 * Downloads the scan shown on a Matricula Online viewer page, e.g.
 * {@code https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-001/?pg=13}.
 * The page's address is kept with the evidence: it is a
 * {@value #EVIDENCE_TYPE} with the {@value #URL_ATTRIBUTE}.
 * <p>
 * The viewer page embeds {@code "files": ["/image/<base64url>/", ...]}; each
 * entry decodes to a public {@code hosted-images.matricula-online.eu/...jpg}
 * address, which is fetched directly.
 */
public final class MatriculaOnline {

    public static final String EVIDENCE_TYPE = "MatriculaOnline";
    public static final String URL_ATTRIBUTE = "url";
    /** What's added to the evidence types if there's no {@value #EVIDENCE_TYPE}. */
    static final String EVIDENCE_TYPE_TEXT = "type " + EVIDENCE_TYPE + " { Text! " + URL_ATTRIBUTE + " }\n";
    public static final String EXAMPLE = "https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-001/?pg=13";
    static final String HOST = "data.matricula-online.eu";

    private static final Pattern PG     = Pattern.compile("(?:^|&)pg=(\\d+)");
    private static final Pattern FILES  = Pattern.compile("\"files\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL);
    private static final Pattern STRING = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final String PREFIX = "/image/";

    private MatriculaOnline() {}



    // the evidence type

    /**
     * @return why the schema's {@value #EVIDENCE_TYPE} evidence type can't
     *         keep a page's address, null if it can or there is none yet
     */
    public static String problem(final Schema schema) {
        final Type type = schema.getEvidenceType(EVIDENCE_TYPE);
        if(type == null) {
            return null;
        }
        final Attribute url = type.getAttribute(URL_ATTRIBUTE);
        return url!=null && url.getPrimitive()==Primitive.TEXT
               ? null
               : "The evidence type " + EVIDENCE_TYPE + " needs a text attribute \"" + URL_ATTRIBUTE
                 + "\" for the page's address.\nAdd it in Knowledge › Edit schema.";
    }

    /**
     * @param schema without a {@link #problem}
     * @return the schema with a {@value #EVIDENCE_TYPE} evidence type: the
     *         schema itself if it has one, else one with
     *         {@code type MatriculaOnline { Text! url }} added
     */
    public static Schema withEvidenceType(final Schema schema) {
        if(schema.getEvidenceType(EVIDENCE_TYPE) != null) {
            return schema;
        }
        final String text = schema.getEvidenceTypesText();
        final String separator = text.trim().isEmpty() ? "" : text.endsWith("\n") ? "\n" : "\n\n";
        try {
            return Schema.parse(text + separator + EVIDENCE_TYPE_TEXT, schema.getObjectTypesText());
        } catch(final SchemaException ex) {
            throw new IllegalStateException("Adding the evidence type broke the schema", ex);
        }
    }

    /** @return new evidence of the scan downloaded from the page */
    public static Evidence evidence(final ImmutableFileBlob scan, final URI page) {
        return new Evidence(scan).withType(EVIDENCE_TYPE, Collections.singletonMap(URL_ATTRIBUTE, page.toString()));
    }



    // downloading

    /**
     * @param text a viewer page's address, e.g. copied from the browser
     * @return the address
     * @throws IllegalArgumentException if it isn't one, with a message for the user
     */
    public static URI parsePage(final String text) throws IllegalArgumentException {
        final String notAPage = "That's not the address of a Matricula Online page, it starts with https://"
                + HOST + "/";
        final URI page;
        try {
            page = new URI(text.trim());
        } catch(final URISyntaxException ex) {
            throw new IllegalArgumentException(notAPage, ex);
        }
        final String scheme = page.getScheme();
        if(!("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                || page.getHost()==null || !HOST.equals(page.getHost().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException(notAPage);
        }
        return page;
    }

    /**
     * Downloads the scan the viewer page shows. Stops if the thread is
     * interrupted.
     *
     * @return the scan, named like Matricula Online names it
     * @throws IOException with a message for the user
     */
    public static ImmutableFileBlob download(final URI page) throws IOException {
        try {
            final String html = new String(get(https(page.toString()).toURL()), StandardCharsets.UTF_8);
            final URI image = imageAddress(page, html);
            final String path = image.getPath(); //percent-decoded
            return new ImmutableFileBlob(path.substring(path.lastIndexOf('/') + 1), get(image.toURL()));
        } catch(final IllegalArgumentException ex) {
            throw new IOException("Not a Matricula Online viewer page: " + ex.getMessage(), ex);
        }
    }

    /** @return the page number of the viewer page, 1 if none */
    static int pg(final URI page) {
        final String query = page.getRawQuery();
        final Matcher m = PG.matcher(query != null ? query : "");
        return m.find() ? Integer.parseInt(m.group(1)) : 1;
    }

    /**
     * @param page viewer page
     * @param html its content
     * @return the address of the scan shown on it
     */
    static URI imageAddress(final URI page, final String html) throws IOException {
        final Matcher m = FILES.matcher(html);
        if(!m.find()) {
            throw new IOException("Not a Matricula Online viewer page, it shows no scans: " + page);
        }
        final List<String> files = new ArrayList<>();
        for(final Matcher s = STRING.matcher(m.group(1)); s.find(); ) {
            files.add(s.group(1));
        }
        final int pg = pg(page);
        if(pg<1 || pg>files.size()) {
            throw new IOException("The register has " + files.size() + " pages, there's no page " + pg);
        }
        final String file = files.get(pg - 1);
        if(!file.startsWith(PREFIX)) {
            throw new IOException("Unexpected scan entry on the page: " + file);
        }
        final String b64 = file.substring(PREFIX.length()).replaceAll("/+$", "");
        try {
            return https(new String(Base64.getUrlDecoder().decode(b64), StandardCharsets.UTF_8));
        } catch(final IllegalArgumentException ex) {
            throw new IOException("Unexpected scan entry on the page: " + file, ex);
        }
    }

    /** HttpURLConnection won't follow http->https redirects. */
    private static URI https(final String address) throws IllegalArgumentException {
        return URI.create(address.replaceFirst("(?i)^http:", "https:"));
    }

    static byte[] get(final URL url) throws IOException {
        final HttpURLConnection c = (HttpURLConnection)url.openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(60_000);
        try {
            final int code = c.getResponseCode();
            if(code != HttpURLConnection.HTTP_OK) {
                throw new IOException("Matricula Online answered " + code + " for " + url);
            }
            try(final InputStream in = c.getInputStream();
                final ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                final byte[] buffer = new byte[8192];
                for(int n; (n = in.read(buffer)) != -1; ) {
                    if(Thread.currentThread().isInterrupted()) {
                        throw new InterruptedIOException("Cancelled");
                    }
                    out.write(buffer, 0, n);
                }
                final long length = c.getContentLengthLong(); //-1 if unknown
                if(length>=0 && out.size()!=length) { //just ends if the connection broke
                    throw new IOException("The download was cut off, try again");
                }
                return out.toByteArray();
            }
        } catch(final UnknownHostException ex) {
            throw new IOException("Can't find " + url.getHost() + ": are you online?", ex);
        } catch(final SocketTimeoutException ex) {
            throw new IOException(url.getHost() + " didn't answer in time, try again later", ex);
        } finally {
            c.disconnect();
        }
    }
}
