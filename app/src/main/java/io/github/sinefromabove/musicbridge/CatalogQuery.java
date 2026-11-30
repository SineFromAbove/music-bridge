package io.github.sinefromabove.musicbridge;

import java.util.ArrayList;
import java.util.List;

/** Search terms and possible title/artist boundaries derived only from the current command. */
final class CatalogQuery {
    final List<String> terms = new ArrayList<>();
    final List<String> exactKeys = new ArrayList<>();
    final List<Fields> pairs = new ArrayList<>();
    final String titleOnly;
    final String cacheKey;

    CatalogQuery(SearchRequest request) {
        List<String> phrases = CommandInterpreter.alternatives(request.query);
        String text = phrases.get(0);
        for (String phrase : phrases) {
            exactKeys.add(MetadataMatcher.key(phrase));
            if (phrase.length() < text.length()) text = phrase;
        }
        cacheKey = request.query.length() + ":" + request.query + request.title.length() + ":" + request.title + request.artist;
        boolean hasBoth = !request.title.isEmpty() && !request.artist.isEmpty();
        String[] parts = hasBoth ? new String[]{request.title, request.artist} : CommandInterpreter.spokenPair(text);
        titleOnly = hasBoth ? "" : MetadataMatcher.key(text);
        if (parts != null) {
            pairs.add(new Fields(parts[0], parts[1], true));
            // A short standalone phrase such as "Stand by Me" may be the entire title.
            if (!hasBoth && text.split(" ").length <= 3) addTerm(text);
            else addTerm(parts[0] + " " + parts[1]);
            addTerm(parts[0]);
            addTerm(parts[1]);
        } else {
            addTerm(text);
            String[] words = text.split(" ");
            if (words.length < 2 || words.length > 18 || text.length() > 200) return;
            // Gemini can send just "title artist", without any media fields or separator.
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) != ' ') continue;
                String left = text.substring(0, i), right = text.substring(i + 1);
                pairs.add(new Fields(left, right, false));
                pairs.add(new Fields(right, left, false));
            }
            int cut = words.length > 3 ? text.lastIndexOf(' ', text.lastIndexOf(' ') - 1) : text.lastIndexOf(' ');
            addTerm(request.title.isEmpty() ? text.substring(0, cut) : request.title);
            addTerm(request.artist.isEmpty() ? text.substring(cut + 1) : request.artist);
        }
    }

    private void addTerm(String text) {
        if (!text.isEmpty() && text.length() <= 400 && !terms.contains(text)) terms.add(text);
    }

    static final class Fields {
        final String title, artist;
        final boolean distinctiveTitle;

        Fields(String title, String artist, boolean explicit) {
            this.title = MetadataMatcher.key(title);
            this.artist = MetadataMatcher.key(artist);
            distinctiveTitle = explicit && title.split(" ").length >= 3 && this.title.length() >= 10;
        }
    }
}
