package genealogy.matricula;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


//thx Claude

/**
 * Downloads the raw scan behind a Matricula Online viewer page, e.g.
 * {@code https://data.matricula-online.eu/en/oesterreich/wien/01-st-stephan/01-001/?pg=13}.
 * <p>
 * The viewer page embeds {@code "files": ["/image/<base64url>/", ...]}; each entry decodes to a
 * public {@code hosted-images.matricula-online.eu/...jpg} URL, which is fetched directly.
 */
public final class MatriculaDownloader {
    private static final Pattern PG     = Pattern.compile("(?:^|&)pg=(\\d+)");
    private static final Pattern FILES  = Pattern.compile("\"files\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL);
    private static final Pattern STRING = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final String PREFIX = "/image/";
    
    private MatriculaDownloader() {}
    
    
    
    /** Viewer page URL -> (filename, bytes) of the scan shown on that page. */
    public static Matricula download(final String pageUrl) throws IOException {
        try {
            final URI page = URI.create(pageUrl);
            final String html = new String(get(page.toURL()), StandardCharsets.UTF_8);

            final List<String> files = strings(FILES, html);
            final int pg = pg(page);
            if(pg < 1 || pg > files.size()) {
                throw new IOException("pg=" + pg + " out of range 1.." + files.size());
            }
            final String file = files.get(pg - 1);
            if(!file.startsWith(PREFIX)) {
                throw new IOException("unexpected file entry: " + file);
            }
            final String b64 = file.substring(PREFIX.length()).replaceAll("/+$", "");
            final String imageUrl = new String(Base64.getUrlDecoder().decode(b64), StandardCharsets.UTF_8)
                    .replaceFirst("^http:", "https:");   // HttpURLConnection won't follow http->https redirects

            final String path = URI.create(imageUrl).getPath();   // percent-decoded
            final String filename = path.substring(path.lastIndexOf('/') + 1);
            return new Matricula(pageUrl, filename, get(new URL(imageUrl)));
        } catch(final NullPointerException | IllegalArgumentException ex) {
            throw new IOException(ex);
        }
    }
    
    
    
    private static int pg(final URI uri) {
        final String query = uri.getRawQuery();
        final Matcher m = PG.matcher(query != null ? query : "");
        return m.find() ? Integer.parseInt(m.group(1)) : 1;
    }
    
    private static List<String> strings(final Pattern array, final String html) throws IOException {
        final Matcher m = array.matcher(html);
        if(!m.find()) {
            throw new IOException("not found in page: " + array.pattern());
        }
        final List<String> out = new ArrayList<>();
        for(final Matcher s = STRING.matcher(m.group(1)); s.find(); ) {
            out.add(s.group(1));
        }
        return out;
    }
    
    private static byte[] get(final URL url) throws IOException {
        final HttpURLConnection c = (HttpURLConnection)url.openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(60_000);
        try {
            final int code = c.getResponseCode();
            if(code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code + " for " + url);
            }
            try(final InputStream in = c.getInputStream();
                    final ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                final byte[] buffer = new byte[8192];
                for(int n; (n = in.read(buffer)) != -1; ) {
                    out.write(buffer, 0, n);
                }
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }
    
    public static void main(final String[] args) throws IOException {
        final String url = args.length > 0 ? args[0]
                : "https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-001/?pg=13";
        final Matricula m = download(url);
        System.out.println(m.getFilename() + " : " + m.size() + " bytes");
    }
}
