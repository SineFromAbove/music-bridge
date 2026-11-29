package io.github.sinefromabove.musicbridge;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/** Accepts an unambiguous title/artist pair, never the catalog's first or merely similar result. */
final class MetadataMatcher {
    static SearchRequest select(String raw, List<SearchRequest> candidates) {
        String wanted = key(raw);
        if (wanted.isEmpty()) return null;
        SearchRequest found = null;
        String identity = null;
        for (SearchRequest candidate : candidates) {
            if (candidate == null || candidate.title.isEmpty() || candidate.artist.isEmpty()) continue;
            String title = candidate.title.replaceFirst("(?i)\\s*\\[Explicit\\]\\s*$", "");
            boolean matches = wanted.equals(key(title + " " + candidate.artist))
                || wanted.equals(key(title + " di " + candidate.artist))
                || wanted.equals(key(title + " by " + candidate.artist))
                || wanted.equals(key(candidate.artist + " " + title));
            if (!matches) continue;
            String current = key(title) + "|" + key(candidate.artist);
            if (identity != null && !identity.equals(current)) return null;
            identity = current;
            found = SearchRequest.from(null, title, candidate.artist);
        }
        return found;
    }

    static String key(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
