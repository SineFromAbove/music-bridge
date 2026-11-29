package io.github.sinefromabove.musicbridge;

import java.text.Normalizer;
import java.util.Locale;

/** A search received from a controller, never from saved diagnostic fields. */
final class SearchRequest {
    final String query, title, artist;

    private SearchRequest(String query, String title, String artist) {
        this.query = query; this.title = title; this.artist = artist;
    }

    static SearchRequest from(String raw, String title, String artist) {
        String query = clean(raw), song = clean(title), performer = clean(artist);
        if (query.length() > 4096 || song.length() > 1024 || performer.length() > 1024) return null;
        if (query.isEmpty()) {
            if (song.isEmpty()) return null;
            query = (song + " " + performer).trim();
        } else if (!song.isEmpty() && (!normalized(query).contains(normalized(song))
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

    private static String clean(String value) { return value == null ? "" : value.trim(); }
    static boolean sameTitle(String expected, String observed) {
        String first = normalized(clean(expected).replaceFirst("(?i)\\s*\\[Explicit\\]\\s*$", ""));
        String second = normalized(clean(observed).replaceFirst("(?i)\\s*\\[Explicit\\]\\s*$", ""));
        return !first.isEmpty() && first.equals(second);
    }
    private static String normalized(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
