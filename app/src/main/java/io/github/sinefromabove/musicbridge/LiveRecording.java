package io.github.sinefromabove.musicbridge;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A request for any live performance of a named song by a named artist. */
final class LiveRecording {
    private static final Pattern REQUEST = Pattern.compile(
        "(?iu)^(.+?)\\s+(?:versione\\s+)?(?:live|dal vivo|en vivo|ao vivo)\\s+(?:degli|delle|della|dello|dei|del|di|by|de|da|dos|von)\\s+(.+)$");
    private static final Pattern LIVE_VERSION = Pattern.compile("(?iu)\\b(live|dal vivo|en vivo|ao vivo)\\b");
    final String title, artist;

    private LiveRecording(String title, String artist) { this.title = title; this.artist = artist; }

    static LiveRecording parse(SearchRequest request) {
        Matcher m = REQUEST.matcher(CommandInterpreter.searchText(request.query));
        if (!m.matches()) return null;
        return new LiveRecording(m.group(1).trim(), m.group(2).trim());
    }

    boolean matches(String baseTitle, String version, String creditedArtist) {
        return SearchRequest.sameTitle(title, baseTitle) && SearchRequest.sameTitle(artist, creditedArtist)
            && LIVE_VERSION.matcher(version).find();
    }

    SearchRequest localSearch() { return SearchRequest.from(null, title + " live", artist); }
}
