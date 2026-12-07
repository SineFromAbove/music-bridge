package io.github.sinefromabove.musicbridge;

/** A search received from a controller, never from saved diagnostic fields. */
final class SearchRequest {
    final String query, title, artist;
    final boolean originalSearch;
    private static final java.util.regex.Pattern EDITION = java.util.regex.Pattern.compile(
        "(?iu)\\b(live|dal vivo|en vivo|ao vivo|en direct|amazon originals?|amazon music originals?|acoustic|acustic[oa]|unplugged|remix|remaster(?:ed)?)\\b");

    boolean specificEdition() { return EDITION.matcher(query + " " + title).find(); }

    boolean matchesPlayback(String observedTitle, String observedArtist) {
        if (observedTitle == null || observedTitle.isEmpty()) return false;
        if (matchesFields(observedTitle, observedArtist)) return true;
        String cleaned = observedTitle.replaceFirst("(?i)\\s*\\[Explicit\\]$", "").trim();
        LiveRecording live = LiveRecording.parse(this);
        if (live != null) {
            java.util.regex.Matcher version = LIVE_SUFFIX.matcher(cleaned);
            if (version.find() && live.matches(cleaned.substring(0, version.start()), version.group(), observedArtist)) return true;
        }
        if (specificEdition()) return false;
        String base = COMMON_EDITION.matcher(cleaned).replaceFirst("").trim();
        return !base.equals(observedTitle) && matchesFields(base, observedArtist);
    }

    private static final java.util.regex.Pattern LIVE_SUFFIX = java.util.regex.Pattern.compile(
        "(?iu)\\s*(?:[-–—]|[\\[(])\\s*(?:live|dal vivo|en vivo|ao vivo)\\b.*$");
    private static final java.util.regex.Pattern COMMON_EDITION = java.util.regex.Pattern.compile(
        "(?iu)\\s*(?:[-–—]|[\\[(])\\s*(?:radio edit|(?:\\d{4} )?remaster(?:ed)?(?: \\d{4})?)\\s*[)\\]]?$");

    private boolean matchesFields(String observedTitle, String observedArtist) {
        if (!title.isEmpty() && !artist.isEmpty())
            return sameTitle(title, observedTitle) && sameTitle(artist, observedArtist);
        String text = CommandInterpreter.searchText(query);
        if (sameTitle(text, observedTitle)) return artist.isEmpty() || sameTitle(artist, observedArtist);
        return observedArtist != null && !observedArtist.isEmpty()
            && CommandInterpreter.matches(text, observedTitle, observedArtist);
    }

    SearchRequest originalForAmazon() {
        String text = CommandInterpreter.searchText(query);
        if (!artist.isEmpty() && sameTitle(text, title)) text += " " + artist;
        return new SearchRequest(text, title, artist, true);
    }

    private SearchRequest(String query, String title, String artist) {
        this(query, title, artist, false);
    }

    private SearchRequest(String query, String title, String artist, boolean originalSearch) {
        this.query = query; this.title = title; this.artist = artist;
        this.originalSearch = originalSearch;
    }

    static SearchRequest from(String raw, String title, String artist) {
        String query = clean(raw), song = clean(title), performer = clean(artist);
        if (query.length() > 4096 || song.length() > 1024 || performer.length() > 1024) return null;
        if (song.isEmpty() && performer.isEmpty() && ("music".equalsIgnoreCase(query) || "musica".equalsIgnoreCase(query))) return null;
        if (query.isEmpty()) {
            if (song.isEmpty()) return null;
            query = (song + " " + performer).trim();
        } else if (!CommandInterpreter.hasSongRequest(query) && !sameTitle(song, query)) {
            return null;
        } else if (!song.isEmpty() && (!MetadataMatcher.key(query).contains(MetadataMatcher.key(song))
            || (!performer.isEmpty() && !sameTitle(query, song) && !CommandInterpreter.matches(query, song, performer)))) {
            // A spoken query must not be replaced/constrained by stale structured fields.
            song = ""; performer = "";
        }
        if (song.isEmpty() || performer.isEmpty()) {
            String[] explicit = CommandInterpreter.quotedPair(query);
            if (explicit != null) { song = explicit[0]; performer = explicit[1]; }
        }
        if (song.length() > 1024 || performer.length() > 1024) return null;
        return new SearchRequest(query, song, performer);
    }

    /** Use only this live command when the catalog is unavailable or has no usable match. */
    SearchRequest bestEffort() {
        if (!title.isEmpty() && !artist.isEmpty()) return new SearchRequest(title + " " + artist, title, artist);
        String text = CommandInterpreter.searchText(query);
        String[] parts = CommandInterpreter.spokenPair(text);
        if (parts != null) return new SearchRequest(parts[0] + " " + parts[1], parts[0], parts[1]);
        // A bare phrase may contain both fields without a boundary. Let the player search it intact.
        return new SearchRequest(text, sameTitle(text, title) ? title : "", "");
    }

    private static String clean(String value) { return value == null ? "" : value.trim(); }
    static boolean sameTitle(String expected, String observed) {
        String first = MetadataMatcher.key(clean(expected).replaceFirst("(?i)\\s*\\[Explicit\\]\\s*$", ""));
        String second = MetadataMatcher.key(clean(observed).replaceFirst("(?i)\\s*\\[Explicit\\]\\s*$", ""));
        return !first.isEmpty() && first.equals(second);
    }
}
