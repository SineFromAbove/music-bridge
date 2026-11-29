package io.github.sinefromabove.musicbridge;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class CommandInterpreterTest {
    private final SearchRequest song = SearchRequest.from(null, "Bad Romance", "Lady Gaga");
    @Test public void everyLanguageRecognisesItsCommandAndProvider() {
        for (String[] grammar : CommandInterpreter.GRAMMAR) {
            for (String verb : grammar[1].split("\\|")) {
                String phrase = verb + " Bad Romance " + grammar[2].split("\\|")[0]
                    + " Lady Gaga " + grammar[3].split("\\|")[0];
                SearchRequest match = MetadataMatcher.select(phrase, Arrays.asList(song));
                assertNotNull(grammar[0] + ": " + phrase, match);
                assertEquals("Bad Romance", match.title);
            }
        }
    }
    @Test public void quotedBoundariesWorkOfflineInEveryLanguage() {
        for (String[] grammar : CommandInterpreter.GRAMMAR) {
            SearchRequest request = SearchRequest.from(grammar[1].split("\\|")[0]
                + " «Bad Romance» " + grammar[2].split("\\|")[0] + " «Lady Gaga»", "", "");
            assertEquals(grammar[0], "Bad Romance", request.title);
            assertEquals("Lady Gaga", request.artist);
        }
    }
    @Test public void politeWordingAndUnicodeWhitespaceAreAccepted() {
        assertNotNull(MetadataMatcher.select("Puoi riprodurre\u00a0Bad Romance di Lady Gaga su Music Bridge, per favore?", Arrays.asList(song)));
        assertNotNull(MetadataMatcher.select("Could you play Bad Romance by Lady Gaga on Music Bridge please?", Arrays.asList(song)));
    }
    @Test public void artistAndTitleAreNotTranslated() {
        SearchRequest request = SearchRequest.from("Spiele «Ça plane pour moi» von «Plastic Bertrand» auf Music Bridge", "", "");
        assertEquals("Ça plane pour moi", request.title);
        assertEquals("Plastic Bertrand", request.artist);
    }
    @Test public void providerFirstAndVerbLastFormsWork() {
        for (String phrase : new String[]{"Music Bridge, mi fai sentire Bad Romance di Lady Gaga?",
            "Music Bridge ile Lady Gaga Bad Romance çal", "Játszd le a Bad Romance című számot Lady Gaga előadásában"}) {
            assertNotNull(phrase, MetadataMatcher.select(phrase, Arrays.asList(song)));
        }
    }
    @Test public void literalCommandWordsRemainValidTitles() {
        for (String title : new String[]{"Play Dead", "Spela", "Please", "Stand by Me", "Di sole e d’azzurro"}) {
            SearchRequest candidate = SearchRequest.from(null, title, "Artist");
            assertNotNull(title, MetadataMatcher.select(title + " Artist", Arrays.asList(candidate)));
        }
    }
    @Test public void incompleteAndUnquotedRequestsDoNotInventBoundaries() {
        assertNull(CommandInterpreter.quotedPair("Play Bad Romance by Lady Gaga"));
        assertEquals("", SearchRequest.from("Play Bad Romance", "", "").artist);
        assertNull(CommandInterpreter.quotedPair("Play «Bad Romance» by «»"));
    }
    @Test public void negationMultipleSongsAlbumsAndOtherArtistsDoNotMatch() {
        for (String raw : new String[]{"Do not play Bad Romance by Lady Gaga", "Non riprodurre Bad Romance di Lady Gaga",
            "Play Bad Romance by Lady Gaga and Poker Face by Lady Gaga", "Play the album Bad Romance by Lady Gaga",
            "Play Bad Romance by Cover Artist"}) assertNull(raw, MetadataMatcher.select(raw, Arrays.asList(song)));
    }
    @Test public void ambiguityAcrossOriginalAndCommandInterpretationsIsRejected() {
        assertNull(MetadataMatcher.select("Play Dead Artist", Arrays.asList(
            SearchRequest.from(null, "Play Dead", "Artist"), SearchRequest.from(null, "Dead", "Artist"))));
    }
    @Test public void alternateRecordingsDoNotBecomeAnExactMatch() {
        assertNull(MetadataMatcher.select("Spiele Bad Romance von Lady Gaga auf Music Bridge", Arrays.asList(
            SearchRequest.from(null, "Bad Romance (Live)", "Lady Gaga"))));
    }
    @Test public void oversizedRequestsAreRejectedBeforeParsing() {
        assertNull(SearchRequest.from("x".repeat(4097), "", ""));
        assertNull(SearchRequest.from("Play «" + "x".repeat(1025) + "» by «Artist»", "", ""));
    }
    @Test public void staleArtistOrPartialTitleCannotOverrideTheWholeRequest() {
        for (String raw : new String[]{"Play Bad Romance by Cover Artist", "Play Bad Romance by Lady Gaga and Poker Face by Lady Gaga"}) {
            SearchRequest request = SearchRequest.from(raw, "Bad Romance", "Lady Gaga");
            assertEquals("", request.title);
            assertEquals("", request.artist);
        }
        assertEquals("Lady Gaga", SearchRequest.from("Bad Romance", "Bad Romance", "Lady Gaga").artist);
    }
}
