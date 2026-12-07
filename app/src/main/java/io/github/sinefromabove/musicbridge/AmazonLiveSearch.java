package io.github.sinefromabove.musicbridge;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** Public Italian digital-music listings, without an Amazon account or cookies. */
final class AmazonLiveSearch {
    private static final Pattern EDITION = Pattern.compile("(?iu)\\s*(?:[-–—]|[\\(\\[])\\s*(live\\b.*)$");

    private static final Pattern TRACK_ASIN = Pattern.compile("[?&]trackAsin=([A-Z0-9]{10})(?:[&#]|$)");

    static final class Track {
        final SearchRequest song;
        final String asin;
        Track(SearchRequest song, String asin) { this.song = song; this.asin = asin; }
    }

    static Track lookup(LiveRecording request) throws IOException {
        return lookup(request, null);
    }

    static Track lookup(LiveRecording request, String excludedAsin) throws IOException {
        String query = URLEncoder.encode(request.title + " " + request.artist + " live", "UTF-8");
        HttpURLConnection connection = (HttpURLConnection) new URL(
            "https://www.amazon.it/s?k=" + query + "&i=digital-music").openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(3500);
        connection.setReadTimeout(4500);
        connection.setRequestProperty("User-Agent", "MusicBridge/" + BuildConfig.VERSION_NAME + " Android");
        connection.setRequestProperty("Accept-Language", "it-IT,it;q=0.9");
        try {
            if (connection.getResponseCode() != 200) return null;
            try (InputStream input = connection.getInputStream()) {
                byte[] html = new byte[1200000];
                int size = 0, count;
                // Results precede recommendations and footer scripts. Stop once a complete matching
                // Original is present rather than waiting for the slow tail of a streaming page.
                int nextCheck = 65536;
                while (size < html.length && (count = input.read(html, size, html.length - size)) != -1) {
                    if (Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
                    size += count;
                    if (size >= nextCheck) {
                        Track found = select(request, Jsoup.parse(new String(html, 0, size, java.nio.charset.StandardCharsets.UTF_8)), excludedAsin);
                        if (found != null && found.song.title.toLowerCase(java.util.Locale.ROOT).contains("amazon music original")) return found;
                        nextCheck = size * 2;
                    }
                }
                return select(request, Jsoup.parse(new String(html, 0, size, java.nio.charset.StandardCharsets.UTF_8)), excludedAsin);
            }
        } finally { connection.disconnect(); }
    }

    static Track select(LiveRecording request, Document page) { return select(request, page, null); }

    static Track select(LiveRecording request, Document page, String excludedAsin) {
        Track first = null;
        for (Element card : page.select("[data-component-type=s-search-result]")) {
            Element heading = card.selectFirst("h2[aria-label], h2 span");
            if (heading == null || card.selectFirst("a[href*=trackAsin]") == null) continue;
            String title = heading.hasAttr("aria-label") ? heading.attr("aria-label") : heading.text();
            Matcher edition = EDITION.matcher(title);
            if (!edition.find()) continue;
            for (Element credit : card.select("span + span")) {
                Element label = credit.previousElementSibling();
                if (label == null || !"di".equalsIgnoreCase(label.text().trim())) continue;
                if (!request.matches(title.substring(0, edition.start()), edition.group(1), credit.text())) continue;
                String href = card.selectFirst("a[href*=trackAsin]").attr("href");
                Matcher id = TRACK_ASIN.matcher(href);
                if (!id.find() || id.group(1).equals(excludedAsin)) continue;
                SearchRequest song = SearchRequest.from(null, title, credit.text());
                if (song == null) continue;
                Track match = new Track(song, id.group(1));
                if (edition.group(1).toLowerCase(java.util.Locale.ROOT).contains("amazon music original")) return match;
                if (first == null) first = match;
            }
        }
        return first;
    }
}
