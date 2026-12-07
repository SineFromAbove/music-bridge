package io.github.sinefromabove.musicbridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Comparator;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bounded, offline grammar for text already delivered by Android. No microphone or Gemini calls. */
final class CommandInterpreter {
    // language | play forms | title/artist separators | provider suffixes | polite endings
    static final String[][] GRAMMAR = {
        {"en", "play|put on|please play|can you play|could you play|i want to hear|i would like to listen to|ask Music Bridge to play", "by", "on Music Bridge|using Music Bridge|with Music Bridge|on Amazon Music", "please"},
        {"it", "riproduci|metti|fammi ascoltare|mi fai ascoltare|mi fai sentire|vorrei sentire|vorrei ascoltare|puoi riprodurre|potresti riprodurre|per favore riproduci|chiedi a Music Bridge di riprodurre", "di|degli|delle|della|dello|dei|del", "su Music Bridge|con Music Bridge|su Amazon Music", "per favore|grazie"},
        {"fr", "joue|mets|lance|je veux écouter|peux-tu jouer|demande à Music Bridge de jouer", "de|par", "sur Music Bridge|avec Music Bridge|sur Amazon Music", "s’il te plaît|s'il te plaît"},
        {"de", "spiele|spiel|bitte spiele|ich möchte hören|kannst du spielen|bitte Music Bridge zu spielen", "von", "auf Music Bridge|mit Music Bridge|auf Amazon Music", "bitte"},
        {"es", "reproduce|pon|quiero escuchar|puedes reproducir|pide a Music Bridge que reproduzca", "de|por", "en Music Bridge|con Music Bridge|en Amazon Music", "por favor"},
        {"pt", "reproduz|reproduza|toca|toque|quero ouvir|pede ao Music Bridge para reproduzir", "de|por", "no Music Bridge|com Music Bridge|no Amazon Music", "por favor"},
        {"nl", "speel|speel af|zet op|ik wil luisteren naar|vraag Music Bridge om af te spelen", "van|door", "op Music Bridge|met Music Bridge|op Amazon Music", "alsjeblieft"},
        {"pl", "odtwórz|włącz|chcę posłuchać|poproś Music Bridge o odtworzenie", "wykonawcy|w wykonaniu|od", "w Music Bridge|przez Music Bridge|w Amazon Music", "proszę"},
        {"ro", "redă|pune|vreau să ascult|cere Music Bridge să redea", "de|de la", "pe Music Bridge|cu Music Bridge|pe Amazon Music", "te rog"},
        {"cs", "přehraj|pusť|chci slyšet|požádej Music Bridge o přehrání", "od", "v Music Bridge|přes Music Bridge|v Amazon Music", "prosím"},
        {"sk", "prehraj|pusti|chcem počúvať|požiadaj Music Bridge o prehratie", "od", "v Music Bridge|cez Music Bridge|v Amazon Music", "prosím"},
        {"hu", "játszd le|játszd le a|játssz|szeretném hallgatni", "előadója|előadótól", "a Music Bridge alkalmazásban|Music Bridge alkalmazással|az Amazon Music alkalmazásban", "kérlek"},
        {"el", "παίξε|βάλε|θέλω να ακούσω", "από|του|της", "στο Music Bridge|με το Music Bridge|στο Amazon Music", "παρακαλώ"},
        {"bg", "пусни|възпроизведи|искам да чуя", "от", "в Music Bridge|чрез Music Bridge|в Amazon Music", "моля"},
        {"hr", "pusti|reproduciraj|želim slušati", "od|izvodi", "na Music Bridge|putem Music Bridge|na Amazon Music", "molim"},
        {"sl", "predvajaj|zavrti|želim poslušati", "od|izvaja", "v Music Bridge|prek Music Bridge|v Amazon Music", "prosim"},
        {"sv", "spela|spela upp|jag vill höra", "av", "på Music Bridge|med Music Bridge|på Amazon Music", "tack"},
        {"da", "afspil|spil|jeg vil høre", "af|med", "på Music Bridge|med Music Bridge|på Amazon Music", "tak"},
        {"nb", "spill|spill av|jeg vil høre", "av|med", "på Music Bridge|med Music Bridge|på Amazon Music", "takk"},
        {"fi", "soita|toista|haluan kuulla", "esittäjältä|artistilta", "Music Bridgellä|Music Bridgessä|Amazon Musicissa", "kiitos"},
        {"et", "mängi|esita|tahan kuulata", "esitajalt", "Music Bridge’is|Music Bridge'is|Amazon Musicus", "palun"},
        {"lv", "atskaņo|uzliec|vēlos klausīties", "izpilda|no", "ar Music Bridge|Music Bridge lietotnē|Amazon Music lietotnē", "lūdzu"},
        {"lt", "paleisk|groti|noriu klausytis", "atlieka", "per Music Bridge|Music Bridge programoje|Amazon Music programoje", "prašau"},
        {"uk", "увімкни|відтвори|хочу послухати", "від|виконує", "у Music Bridge|через Music Bridge|в Amazon Music", "будь ласка"},
        {"ru", "включи|воспроизведи|хочу послушать", "от|исполняет", "в Music Bridge|через Music Bridge|в Amazon Music", "пожалуйста"},
        {"tr", "çal|oynat|dinlemek istiyorum", "sanatçı|söyleyen", "Music Bridge ile|Music Bridge üzerinden|Amazon Music ile", "lütfen"},
        {"ca", "reprodueix|posa|vull escoltar", "de|per", "a Music Bridge|amb Music Bridge|a Amazon Music", "si us plau"}
    };
    private static final Pattern SPACE = Pattern.compile("[\\p{Z}\\s]+");
    private static final Pattern QUOTED = Pattern.compile("^[\"“«]([^\"”»]+)[\"”»]\\s+(.+?)\\s+[\"“«]([^\"”»]+)[\"”»]$");
    private static final Pattern SEPARATOR = separatorPattern();
    private static final Pattern NON_PLAYBACK = Pattern.compile(
        "(?iu)^(?:do not play|don['’]t play|non riprodurre|non mettere|no reproduzcas|ne joue pas)(?: |$).*");
    private static final Pattern TWO_REQUESTS = Pattern.compile("(?iu)\\s+(?:and|e|et|und|y)\\s+");

    private static Pattern separatorPattern() {
        Set<String> words = new TreeSet<>(Comparator.comparingInt(String::length).reversed().thenComparing(String::compareTo));
        for (String[] grammar : GRAMMAR)
            for (String word : grammar[2].split("\\|")) words.add(word);
        List<String> options = new ArrayList<>();
        for (String word : words) options.add(Pattern.quote(word));
        return Pattern.compile("(?iu) (?:" + String.join("|", options) + ") ");
    }

    /** A possible field boundary in the spoken text, not an identification in the catalog. */
    static String[] spokenPair(String body) {
        Matcher separators = SEPARATOR.matcher(body);
        String[] result = null;
        // The last separator preserves titles such as "Stand by Me by Ben E. King".
        while (separators.find()) {
            String title = body.substring(0, separators.start()).trim();
            String artist = body.substring(separators.end()).trim();
            if (!title.isEmpty() && !artist.isEmpty()) result = new String[]{title, artist};
        }
        return result;
    }

    static boolean hasSongRequest(String raw) {
        String cleaned = clean(raw);
        if (MetadataMatcher.key(cleaned).isEmpty() || NON_PLAYBACK.matcher(cleaned).matches()) return false;
        for (String[] grammar : GRAMMAR)
            for (String verb : grammar[1].split("\\|")) if (cleaned.equalsIgnoreCase(verb)) return false;
        Matcher joins = TWO_REQUESTS.matcher(cleaned);
        while (joins.find()) {
            if (SEPARATOR.matcher(cleaned.substring(0, joins.start())).find()
                && SEPARATOR.matcher(cleaned.substring(joins.end())).find()) return false;
        }
        return true;
    }

    static String clean(String text) {
        return text == null ? "" : SPACE.matcher(text).replaceAll(" ").trim().replaceFirst("[.!?]+$", "").trim();
    }
    /** Preserve the untouched alternative: a command word can also be part of a real title. */
    static List<String> alternatives(String raw) {
        List<String> result = new ArrayList<>();
        String original = clean(raw);
        result.add(original);
        if (original.length() > 4096) return result;
        for (String[] grammar : GRAMMAR) {
            String body = original.replaceFirst("(?iu)^Music\\s+Bridge\\s*[,;:]\\s*", "");
            // Endings can surround the provider: "... on Music Bridge, please".
            body = suffix(body, grammar[4]);
            body = suffix(body, grammar[3]);
            body = suffix(body, grammar[4]);
            body = prefix(body, grammar[3]);
            body = prefix(body, grammar[1]);
            // Turkish commonly places the playback verb after the requested title.
            if (grammar[0].equals("tr")) body = suffix(body, grammar[1]);
            if (!body.equals(original) && !body.isEmpty() && !result.contains(body)) result.add(body);
        }
        return result;
    }
    static String searchText(String raw) {
        List<String> choices = alternatives(raw);
        String shortest = choices.get(0);
        for (String choice : choices) if (choice.length() < shortest.length()) shortest = choice;
        return shortest;
    }
    /** Only explicitly quoted boundaries are safe without a catalogue or structured controller fields. */
    static String[] quotedPair(String raw) {
        String[] found = null;
        for (String body : alternatives(raw)) {
            Matcher match = QUOTED.matcher(body);
            if (!match.matches()) continue;
            for (String[] grammar : GRAMMAR) for (String separator : grammar[2].split("\\|")) {
                if (!match.group(2).equalsIgnoreCase(separator)) continue;
                String title = match.group(1).trim(), artist = match.group(3).trim();
                if (title.isEmpty() || artist.isEmpty()) continue;
                if (found != null && (!found[0].equals(title) || !found[1].equals(artist))) return null;
                found = new String[]{title, artist};
            }
        }
        return found;
    }
    static boolean matches(String raw, String title, String artist) {
        List<String> keys = new ArrayList<>();
        for (String body : alternatives(raw)) keys.add(MetadataMatcher.key(body));
        return matchesKeys(keys, MetadataMatcher.key(title), MetadataMatcher.key(artist));
    }

    static boolean matchesKeys(List<String> queries, String title, String artist) {
        if (queries.contains(title + artist) || queries.contains(artist + title)
            || queries.contains(title + "cimuszamot" + artist + "eloadasaban")) return true;
        // A separator can be checked solely in the gap between the two known fields.
        for (String wanted : queries) {
            if (wanted.length() <= title.length() + artist.length()
                || !wanted.startsWith(title) || !wanted.endsWith(artist)) continue;
            String gap = wanted.substring(title.length(), wanted.length() - artist.length());
            if (SEPARATOR_KEYS.contains(gap)) return true;
        }
        return false;
    }
    private static final Set<String> SEPARATOR_KEYS = separatorKeys();
    private static Set<String> separatorKeys() {
        Set<String> result = new TreeSet<>();
        for (String[] grammar : GRAMMAR)
            for (String word : grammar[2].split("\\|")) result.add(MetadataMatcher.key(word));
        return result;
    }
    private static String prefix(String text, String options) {
        String best = text;
        for (String option : options.split("\\|"))
            if (text.toLowerCase(Locale.ROOT).startsWith(option.toLowerCase(Locale.ROOT) + " ")) {
                String rest = text.substring(option.length()).trim();
                if (rest.length() < best.length()) best = rest;
            }
        return best;
    }
    private static String suffix(String text, String options) {
        for (String option : options.split("\\|"))
            if (text.toLowerCase(Locale.ROOT).endsWith(" " + option.toLowerCase(Locale.ROOT)))
                return text.substring(0, text.length() - option.length()).trim().replaceFirst(",$", "").trim();
        return text;
    }
    private CommandInterpreter() { }
}
