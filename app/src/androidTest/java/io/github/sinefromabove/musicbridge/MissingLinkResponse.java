package io.github.sinefromabove.musicbridge;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;

/** Replaces only the resolver reply inside this instrumentation process. */
final class MissingLinkResponse {
    static volatile boolean used;
    static volatile boolean requestedTrackDetails;

    static void install() throws Exception {
        URL catalog = new URL("https://api.deezer.com/");
        URL.setURLStreamHandlerFactory(protocol -> !"https".equals(protocol) ? null : new URLStreamHandler() {
            @Override protected URLConnection openConnection(URL url) throws IOException {
                if ("api.deezer.com".equals(url.getHost())) {
                    if (url.getPath().startsWith("/track/")) requestedTrackDetails = true;
                    return new URL(catalog, url.getFile()).openConnection();
                }
                if (!url.toString().equals("https://api.musiclink.one/v2/resolve?q=IT1O72601633"))
                    throw new IOException("Unexpected lookup in Seltsam test");
                return new HttpURLConnection(url) {
                    @Override public int getResponseCode() { return 200; }
                    @Override public InputStream getInputStream() {
                        used = true;
                        String json = "{\"data\":[{\"type\":\"track\",\"isrc\":\"IT1O72601633\",\"platforms\":{}}]}";
                        return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
                    }
                    @Override public void connect() {}
                    @Override public void disconnect() {}
                    @Override public boolean usingProxy() { return false; }
                };
            }
        });
    }
}
