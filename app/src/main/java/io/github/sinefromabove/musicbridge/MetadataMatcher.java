package io.github.sinefromabove.musicbridge;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rank whole title/artist pairs. Ignore catalog ordering except to break equal approximate scores. */
final class MetadataMatcher {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern EXPLICIT = Pattern.compile("(?i)\\s*\\[Explicit\\]\\s*$");
    private static final Pattern VERSION = Pattern.compile("\\s+[\\[(]([^()\\[\\]]+)[)\\]]$");

    static SearchRequest select(String raw, List<SearchRequest> candidates) {
        SearchRequest request = SearchRequest.from(raw, "", "");
        return request == null ? null : rank(new CatalogQuery(request), candidates).song;
    }

    static final class Match {
        SearchRequest song;
        double score;
    }

    static Match rank(CatalogQuery query, List<SearchRequest> candidates) {
        Match best = new Match();
        String identity = "";
        for (SearchRequest candidate : candidates) {
            if (candidate == null || candidate.title.isEmpty() || candidate.artist.isEmpty()) continue;
            String title = EXPLICIT.matcher(candidate.title).replaceFirst("");
            String titleKey = key(title), artistKey = key(candidate.artist);
            double score = score(query, title, titleKey, artistKey);
            if (score <= 0) continue;
            String current = titleKey + "|" + artistKey;
            if (score > best.score) {
                best.score = score;
                best.song = SearchRequest.from(null, title, candidate.artist);
                identity = current;
            } else if (score == 1 && best.score == 1 && !identity.equals(current)) {
                // Exact but conflicting parses, e.g. "Play Dead Artist". Keep the original query.
                best.song = null;
            }
        }
        return best;
    }

    private static double score(CatalogQuery query, String displayTitle, String title, String artist) {
        if (title.isEmpty() || artist.isEmpty()) return 0;
        if (CommandInterpreter.matchesKeys(query.exactKeys, title, artist)) return 1;
        Matcher suffix = VERSION.matcher(displayTitle);
        if (suffix.find()) {
            String version = key(suffix.group(1));
            boolean requested = false;
            for (String phrase : query.exactKeys) if (phrase.contains(version)) requested = true;
            if (!requested) return 0;
        }
        double best = 0;
        double titleOnly = similarity(query.titleOnly, title);
        if (titleOnly >= .88) best = .94 * titleOnly;
        for (CatalogQuery.Fields fields : query.pairs) {
            double t = similarity(fields.title, title);
            if (t < .67) continue;
            double a = similarity(fields.artist, artist);
            if (t == 1 && a == 1) return 1;
            if ((t >= .80 && a >= .45) || (a >= .85 && t >= .67))
                best = Math.max(best, .65 * t + .35 * a);
            // A distinctive, explicitly delimited title can survive a completely garbled artist.
            else if (t == 1 && fields.distinctiveTitle)
                best = Math.max(best, .64 + .1 * a);
        }
        return best;
    }

    /** Spacing, accents and punctuation are already folded; limit edit distance work on long fields. */
    private static double similarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        int max = Math.max(a.length(), b.length());
        int min = Math.min(a.length(), b.length());
        if (max > 128 || min < 3 || min < max * .45) return 0;
        int[] previous = new int[b.length() + 1], current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) previous[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int substitution = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(substitution, 1 + Math.min(previous[j], current[j - 1]));
            }
            int[] tmp = previous; previous = current; current = tmp;
        }
        return 1 - previous[b.length()] / (double) max;
    }

    static String key(String text) {
        if (text == null) return "";
        String folded = MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT);
        return NON_ALPHANUMERIC.matcher(folded).replaceAll("");
    }
}
