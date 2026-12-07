package io.github.sinefromabove.musicbridge;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MusicLink {
    private static final String DEEZER = "https://api.deezer.com/";
    private static final String RESOLVE = "https://api.musiclink.one/v2/resolve?q=";
    static final class Problem extends IOException {
        final int message;
        Problem(int message) { this.message = message; }
    }

    static final class Track {
        final SearchRequest song;
        final String url;
        Track(SearchRequest song, String url) { this.song = song; this.url = url; }
    }

    SearchRequest deezerLive(LiveRecording live) throws Exception {
        String term = "artist:\"" + live.artist.replace("\"", "") + "\" track:\"" + live.title.replace("\"", "") + "\" live";
        JSONArray rows = get(DEEZER + "search?limit=25&q=" + URLEncoder.encode(term, "UTF-8"), null).getJSONArray("data");
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String artist = row.getJSONObject("artist").optString("name");
            String version = row.optString("title_version");
            if (live.matches(row.optString("title_short"), version, artist)) {
                String title = row.optString("title");
                if (!title.contains(version)) title = row.optString("title_short") + " " + version;
                return SearchRequest.from(null, title, artist);
            }
        }
        return null;
    }

    Track resolve(SearchRequest request, PersonalKey linkKey) throws Exception {
        CatalogQuery query = new CatalogQuery(request);
        List<SearchRequest> songs = new ArrayList<>();
        Map<String, Long> ids = new LinkedHashMap<>();
        MetadataMatcher.Match best = new MetadataMatcher.Match();
        for (String term : query.terms) {
            JSONArray rows = get(DEEZER + "search?limit=20&q=" + URLEncoder.encode(term, "UTF-8"), null).getJSONArray("data");
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                long id = row.optLong("id");
                SearchRequest song = SearchRequest.from(null, row.optString("title"), row.getJSONObject("artist").optString("name"));
                if (song == null || id <= 0) continue;
                songs.add(song);
                ids.putIfAbsent(identity(song), id);
            }
            best = MetadataMatcher.rank(query, songs);
            if (best.score == 1 || firstExactTitle(request, songs) != null
                || (best.song != null && best.score >= .80 && !term.equals(query.terms.get(0)))) break;
        }
        if (!convincing(query, best, songs)) {
            SearchRequest titleMatch = firstExactTitle(request, songs);
            if (titleMatch == null) return new Track(request.originalForAmazon(), null);
            best.song = titleMatch;
        }
        // Locked playback uses the identified fields. Resolving a URL cannot change its destination.
        if (linkKey == null || linkKey.rateLimited()) return new Track(best.song, null);
        String snapshot = linkKey.savedValue();
        String key;
        try { key = linkKey.read(snapshot); }
        catch (Exception unreadable) { throw new Problem(R.string.ml_invalid); }
        Long id = ids.get(identity(best.song));
        if (id == null) return new Track(best.song, null);
        JSONObject details = get(DEEZER + "track/" + id, null);
        String isrc = details.optString("isrc");
        if (!isrc.matches("[A-Z]{2}[A-Z0-9]{3}[0-9]{7}")) return new Track(best.song, null);
        JSONObject response;
        try {
            response = get(RESOLVE + isrc, key, linkKey, snapshot);
        } catch (Problem unavailable) {
            if (unavailable.message != R.string.ml_missing && unavailable.message != R.string.ml_limit) throw unavailable;
            return new Track(best.song, null);
        }
        try {
            return new Track(best.song, trackUrl(response, isrc));
        } catch (Problem mismatch) {
            if (mismatch.message != R.string.ml_missing) throw mismatch;
            return new Track(request.originalForAmazon(), null);
        }
    }

    static String trackUrl(JSONObject response, String isrc) throws Problem {
        JSONArray rows = response.optJSONArray("data");
        if (rows == null) throw new Problem(R.string.ml_network);
        boolean recognized = false;
        String url = null;
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject song = rows.optJSONObject(i);
            if (song == null || !"track".equals(song.optString("type")) || !isrc.equalsIgnoreCase(song.optString("isrc"))) continue;
            recognized = true;
            JSONObject links = song.optJSONObject("platforms");
            String candidate = links == null ? null : amazonUrl(links.optString("amazon_music"));
            if (candidate == null) continue;
            if (url != null && !url.equals(candidate)) throw new Problem(R.string.ml_missing);
            url = candidate;
        }
        if (!recognized && rows.length() > 0) throw new Problem(R.string.ml_missing);
        return url;
    }

    static boolean convincing(CatalogQuery query, MetadataMatcher.Match best, List<SearchRequest> songs) {
        if (best.song == null || best.score < .70) return false;
        String winner = identity(best.song);
        for (SearchRequest other : songs) {
            if (identity(other).equals(winner)) continue;
            MetadataMatcher.Match alternative = MetadataMatcher.rank(query, java.util.Collections.singletonList(other));
            if (best.score - alternative.score < .035) return false;
        }
        return true;
    }

    // For a title-only request several credited artists may be valid. Preserve the catalogue's
    // relevance order among exact titles. An explicit artist must always constrain the match.
    static SearchRequest firstExactTitle(SearchRequest request, List<SearchRequest> songs) {
        String text = CommandInterpreter.searchText(request.query);
        if (!request.artist.isEmpty() || request.specificEdition() || CommandInterpreter.spokenPair(text) != null) return null;
        for (SearchRequest song : songs) {
            if (SearchRequest.sameTitle(text, song.title)) return song;
        }
        return null;
    }

    private static String identity(SearchRequest song) {
        return MetadataMatcher.key(song.title.replaceFirst("(?i)\\s*\\[Explicit\\]$", "")) + "|" + MetadataMatcher.key(song.artist);
    }

    static String amazonUrl(String raw) {
        try {
            URI uri = URI.create(raw);
            String host = uri.getHost();
            if (!"https".equals(uri.getScheme()) || host == null || uri.getRawUserInfo() != null || uri.getPort() != -1
                || !host.matches("music\\.amazon\\.(com|it|de|fr|es|co\\.uk|co\\.jp|com\\.au|ca|com\\.br|com\\.mx|in)")) return null;
            Matcher track = Pattern.compile("/tracks/([A-Z0-9]{10})/?").matcher(uri.getRawPath());
            String asin;
            if (track.matches()) asin = track.group(1);
            else {
                if (!uri.getRawPath().matches("/albums/[A-Z0-9]{10}/?") || uri.getRawQuery() == null) return null;
                Matcher field = Pattern.compile("(?:^|&)trackAsin=([A-Z0-9]{10})(?=&|$)").matcher(uri.getRawQuery());
                if (!field.find()) return null;
                asin = field.group(1);
                if (field.find()) return null;
            }
            return "https://" + host + "/tracks/" + asin + "?do=play";
        } catch (IllegalArgumentException error) { return null; }
    }

    private JSONObject get(String address, String key) throws Exception {
        return get(address, key, null, null);
    }

    private JSONObject get(String address, String key, PersonalKey usage, String snapshot) throws Exception {
        if (Thread.currentThread().isInterrupted()) throw new IOException();
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(key == null ? 4000 : 20000);
        connection.setRequestProperty("Accept", "application/json");
        if (key != null) connection.setRequestProperty("Authorization", "Bearer " + key);
        try {
            if (usage != null) {
                connection.connect();
                usage.countRequest(snapshot);
            }
            int code = connection.getResponseCode();
            if (key != null && (code == 401 || code == 403)) throw new Problem(R.string.ml_invalid);
            if (usage != null && code == 429) {
                usage.recordLimit(snapshot, connection.getHeaderField("Retry-After"));
                throw new Problem(R.string.ml_limit);
            }
            if (code == 404) throw new Problem(R.string.ml_missing);
            if (code != 200) throw new IOException();
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted() || bytes.size() + n > 1048576) throw new IOException();
                    bytes.write(buffer, 0, n);
                }
                return new JSONObject(bytes.toString("UTF-8"));
            }
        } finally { connection.disconnect(); }
    }
}
