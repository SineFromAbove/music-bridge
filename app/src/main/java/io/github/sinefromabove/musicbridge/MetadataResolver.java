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

/** Public metadata only; does not fetch previews, audio, artwork, accounts or credentials. */
final class MetadataResolver {
    private final Map<String, SearchRequest> cache = new LinkedHashMap<String, SearchRequest>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, SearchRequest> item) { return size() > 50; }
    };

    SearchRequest resolve(String query) throws Exception {
        String key = MetadataMatcher.key(query);
        if (cache.containsKey(key)) return cache.get(key);
        URL url = new URL("https://itunes.apple.com/search?entity=song&media=music&country=IT&limit=25&term="
            + URLEncoder.encode(CommandInterpreter.searchText(query), StandardCharsets.UTF_8.name()));
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(4500);
        connection.setReadTimeout(5500);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "MusicBridge/" + BuildConfig.VERSION_NAME + " Android");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Risposta del catalogo metadati non disponibile");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = input.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted()) throw new IOException("Ricerca annullata");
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
            SearchRequest selected = MetadataMatcher.select(query, candidates);
            if (selected == null) throw new IOException("Nessuna corrispondenza univoca di titolo e artista");
            cache.put(key, selected);
            return selected;
        } finally { connection.disconnect(); }
    }
}
