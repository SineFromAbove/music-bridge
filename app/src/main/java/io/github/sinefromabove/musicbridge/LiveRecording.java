package io.github.sinefromabove.musicbridge;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A request for any live performance of a named song by a named artist. */
final class LiveRecording {
    private static final Pattern REQUEST = Pattern.compile(
        "(?iu)^(.+?)\\s+(?:versione\\s+)?(?:live|dal vivo|en vivo|ao vivo)\\s+(?:degli|delle|della|dello|dei|del|di|by|de|da|dos|von)\\s+(.+)$");
    private static final Pattern LIVE_VERSION = Pattern.compile("(?iu)\\b(live|dal vivo|en vivo|ao vivo)\\b");
    private static final Pattern BARE_ARTIST = Pattern.compile("(?iu)^(.+?)\\s+live\\s+(.+)$");
    final String title, artist;
    private final SearchRequest fallback;
    private final String exactEdition;

    private LiveRecording(Matcher parts, SearchRequest fallback) {
        this(parts.group(1).trim(), parts.group(2).trim(), fallback, "");
    }

    private LiveRecording(String title, String artist, SearchRequest fallback, String exactEdition) {
        this.title = title;
        this.artist = artist;
        this.exactEdition = exactEdition;
        this.fallback = fallback;
    }

    static LiveRecording parse(SearchRequest request) {
        String text = CommandInterpreter.searchText(request.query);
        Matcher m = REQUEST.matcher(text);
        if (m.matches()) return new LiveRecording(m, null);
        m = BARE_ARTIST.matcher(text);
        if (!m.matches() || CommandInterpreter.spokenPair(m.group(2)) != null) return null;
        // Without a separator this is a hypothesis. Preserve the wording unless a catalog confirms it.
        return new LiveRecording(m, request.originalForAmazon());
    }

    static LiveRecording exactRequest(SearchRequest search) {
        String title = search.title, artist = search.artist;
        if (title.isEmpty() || artist.isEmpty()) {
            String[] pair = CommandInterpreter.spokenPair(CommandInterpreter.searchText(search.query));
            if (pair == null) return null;
            title = pair[0];
            artist = pair[1];
        }
        Matcher marker = LIVE_VERSION.matcher(title);
        if (!marker.find() || marker.start() == 0) return null;
        String base = title.substring(0, marker.start()).replaceFirst("[\\p{Punct}–—\\s]+$", "").trim();
        if (base.isEmpty()) return null;
        return new LiveRecording(base, artist, search, title);
    }

    static boolean hasLiveMarker(String text) { return LIVE_VERSION.matcher(text).find(); }

    boolean matches(String baseTitle, String version, String creditedArtist) {
        return SearchRequest.sameTitle(title, baseTitle) && SearchRequest.sameTitle(artist, creditedArtist)
            && LIVE_VERSION.matcher(version).find()
            && (exactEdition.isEmpty() || SearchRequest.sameTitle(exactEdition, baseTitle + " " + version));
    }

    SearchRequest localSearch() { return fallback != null ? fallback : SearchRequest.from(null, title + " live", artist); }
}
