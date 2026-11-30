package io.github.sinefromabove.musicbridge;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Public metadata only; does not fetch previews, audio, artwork, accounts or credentials. */
final class MetadataResolver {
    private final Map<String, SearchRequest> cache = new LinkedHashMap<String, SearchRequest>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, SearchRequest> item) { return size() > 50; }
    };

    SearchRequest resolve(SearchRequest request) throws Exception {
        CatalogQuery query = new CatalogQuery(request);
        SearchRequest cached = cache.get(query.cacheKey);
        if (cached != null) return cached;
        List<SearchRequest> candidates = new ArrayList<>();
        MetadataMatcher.Match best = new MetadataMatcher.Match();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // Full request, then title alone, and finally artist alone if the title search was inconclusive.
        for (String term : query.terms) {
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remaining < 200) break;
            if (Thread.currentThread().isInterrupted()) throw new IOException("Ricerca annullata");
            try {
                candidates.addAll(lookup(term, deadline));
            } catch (IOException failure) {
                if (best.song == null) throw failure;
                break;
            }
            best = MetadataMatcher.rank(query, candidates);
            if (best.score == 1 || (best.song != null && best.score >= .80
                && !term.equals(query.terms.get(0)))) break;
        }
        if (Thread.currentThread().isInterrupted()) throw new IOException("Ricerca annullata");
        if (best.song == null) throw new IOException("Nessuna corrispondenza utile nel catalogo");
        if (best.score == 1) cache.put(query.cacheKey, best.song);
        return best.song;
    }

    private List<SearchRequest> lookup(String term, long deadline) throws Exception {
        URL url = new URL("https://itunes.apple.com/search?entity=song&media=music&country=IT&limit=25&term="
            + URLEncoder.encode(term, StandardCharsets.UTF_8.name()));
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        int timeout = (int) Math.max(1, Math.min(2200, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())));
        connection.setConnectTimeout(timeout);
        connection.setReadTimeout(timeout);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "MusicBridge/" + BuildConfig.VERSION_NAME + " Android");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Risposta del catalogo metadati non disponibile");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = input.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted() || System.nanoTime() >= deadline)
                        throw new IOException("Ricerca scaduta o annullata");
                    if (bytes.size() + count > 1_048_576) throw new IOException("Risposta metadati troppo grande");
                    bytes.write(buffer, 0, count);
                }
            }
            JSONArray results = new JSONObject(bytes.toString(StandardCharsets.UTF_8.name())).getJSONArray("results");
            List<SearchRequest> candidates = new ArrayList<>();
            for (int index = 0; index < results.length(); index++) {
                JSONObject item = results.getJSONObject(index);
                if (!"song".equals(item.optString("kind"))) continue;
                candidates.add(SearchRequest.from(null, item.optString("trackName"), item.optString("artistName")));
            }
            return candidates;
        } finally { connection.disconnect(); }
    }
}
