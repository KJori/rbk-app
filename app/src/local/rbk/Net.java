package local.rbk;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * The only place that opens network connections. Called from the refill button only.
 * Tests swap {@link #http} and {@link #background} for fakes.
 */
final class Net {
    private Net() {}

    interface Http {
        /** Body of a GET as UTF-8 text; throws on anything but HTTP 200. */
        String get(String url) throws IOException;
    }

    static final int MAX_BYTES = 2 * 1024 * 1024;

    static Http http = Net::realGet;
    static Executor background = Executors.newSingleThreadExecutor();

    private static String realGet(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(15_000);
            c.setReadTimeout(20_000);
            c.setInstanceFollowRedirects(true);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", "rbk-app (+https://github.com/KJori/rbk-app)");
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code + " for " + url);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_BYTES) throw new IOException("Response too large: " + url);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }
    }
}
