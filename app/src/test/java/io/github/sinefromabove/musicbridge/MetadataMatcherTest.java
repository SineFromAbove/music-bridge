package io.github.sinefromabove.musicbridge;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class MetadataMatcherTest {
    @Test public void titleOnlyUsesFirstExactTitleButNeverDiscardsRequestedArtist() {
        java.util.List<SearchRequest> songs = Arrays.asList(song("Blinding Lights (Live)", "Cover"),
            song("Blinding Lights", "The Weeknd"), song("Blinding Lights", "Cover"));
        assertEquals("The Weeknd", MusicLink.firstExactTitle(SearchRequest.from("Blinding Lights", "", ""), songs).artist);
        assertNull(MusicLink.firstExactTitle(SearchRequest.from("Blinding Lights di Cover", "", ""), songs));
        assertNull(MusicLink.firstExactTitle(SearchRequest.from("Blinding Lights live", "", ""), songs));
    }
    @Test public void confirmsOnlyTheRecordingActuallyReported() {
        SearchRequest song = SearchRequest.from(null, "La solitudine", "Laura Pausini");
        assertTrue(song.matchesPlayback("La Solitudine", "Laura Pausini"));
        assertFalse(song.matchesPlayback("La solitudine", "Cover Band"));
        assertFalse(song.matchesPlayback("La solitudine (Live)", "Laura Pausini"));
        assertFalse(song.matchesPlayback(null, null));
        assertTrue(SearchRequest.from("Alors on danse de Stromae", "", "").matchesPlayback("Alors on danse", "Stromae"));
        assertTrue(SearchRequest.from("Alors on danse de Stromae", "", "").matchesPlayback("Alors on danse (Radio Edit) [Explicit]", "Stromae"));
        assertFalse(SearchRequest.from("Alors on danse live de Stromae", "", "").matchesPlayback("Alors on danse (Radio Edit)", "Stromae"));
        assertTrue(SearchRequest.from("Hotel California live degli Eagles", "", "").matchesPlayback("Hotel California (Live On MTV, 1994)", "Eagles"));
        assertTrue(SearchRequest.from("Blinding Lights", "", "").matchesPlayback("Blinding Lights", "The Weeknd"));
        assertFalse(SearchRequest.from("I'm So Sorry live Imagine Dragons", "", "").matchesPlayback("Training Season", "Dua Lipa"));
    }
    private SearchRequest song(String title, String artist) { return SearchRequest.from(null, title, artist); }
    @Test public void skipsRemixesBeforeExactResult() {
        SearchRequest result = MetadataMatcher.select("Bad Romance Lady Gaga", Arrays.asList(
            song("Bad Romance (Remix)", "Lady Gaga"), song("Bad Romance", "Lady Gaga")));
        assertNotNull(result); assertEquals("Bad Romance", result.title); assertEquals("Lady Gaga", result.artist);
    }
    @Test public void duplicateAlbumsAreNotAmbiguous() {
        assertNotNull(MetadataMatcher.select("Bad Romance Lady Gaga", Arrays.asList(
            song("Bad Romance", "Lady Gaga"), song("Bad Romance", "Lady Gaga"))));
    }
    @Test public void ambiguousFieldBoundariesAreRejected() {
        assertNull(MetadataMatcher.select("Foo Bar Baz", Arrays.asList(song("Foo Bar", "Baz"), song("Foo", "Bar Baz"))));
    }
    @Test public void doesNotPickAnUnrelatedFirstResult() {
        assertNull(MetadataMatcher.select("Bad Romance Lady Gaga", Arrays.asList(song("Easy Lover", "Miley Cyrus"))));
    }
    @Test public void acceptsExplicitSeparatorAndTitlePunctuation() {
        SearchRequest result = MetadataMatcher.select("Love Drug di Lady Gaga", Arrays.asList(song("LoveDrug", "Lady Gaga")));
        assertNotNull(result); assertEquals("LoveDrug", result.title);
    }
    @Test public void doesNotSubstituteAnotherArtist() {
        assertNull(MetadataMatcher.select("Bad Romance Lady Gaga", Arrays.asList(song("Bad Romance", "Cover Artist"))));
    }
    @Test public void correctsMisheardArtistWithAndWithoutASeparator() {
        for (String phrase : new String[]{"Metti Che Guaio L'Amore di Seltz Men", "Che guaio l amore Seltz Men"}) {
            SearchRequest result = MetadataMatcher.select(phrase, Arrays.asList(song("Che Guaio L'Amore", "Other Artist"),
                song("Che Guaio", "Elsa"), song("Che Guaio L'Amore", "Seltsam")));
            assertNotNull(phrase, result);
            assertEquals("Seltsam", result.artist);
        }
    }
    @Test public void structuredFieldsMayAlsoBeTranscriptionErrors() {
        CatalogQuery query = new CatalogQuery(SearchRequest.from("Che Guaio L'Amore", "Che Guaio L'Amore", "Seltz Men"));
        assertEquals(Arrays.asList("Che Guaio L'Amore Seltz Men", "Che Guaio L'Amore", "Seltz Men"), query.terms);
        SearchRequest result = MetadataMatcher.rank(query, Arrays.asList(song("Che Guaio L'Amore", "Other Artist"),
            song("Che Guaio L'Amore", "Seltsam"))).song;
        assertEquals("Seltsam", result.artist);
        assertNotEquals(query.cacheKey,
            new CatalogQuery(SearchRequest.from("Che Guaio L'Amore", "Che Guaio L'Amore", "Other Artist")).cacheKey);
    }
    @Test public void canRecoverASlightlyMisheardTitleWithAnAccurateArtist() {
        assertEquals("Bad Romance", MetadataMatcher.select("Bad Romans Lady Gaga", Arrays.asList(
            song("Poker Face", "Lady Gaga"), song("Bad Romance", "Lady Gaga"))).title);
    }
    @Test public void aBareTranscriptStillGeneratesSearchesWhenTheFullTermReturnsNothing() {
        CatalogQuery query = new CatalogQuery(SearchRequest.from("Che guaio l amore Seltz Men", "", ""));
        assertEquals(Arrays.asList("Che guaio l amore Seltz Men", "Che guaio l amore", "Seltz Men"), query.terms);
        assertEquals("Stand by Me", new CatalogQuery(SearchRequest.from("Play Stand by Me", "", "")).terms.get(0));
    }
    @Test public void closestDistinctiveTitleBeatsIrrelevantFirstCatalogResult() {
        assertEquals("Seltsam", MetadataMatcher.select("Che Guaio L'Amore di Completely Garbled", Arrays.asList(
            song("Che Guaio", "Elsa"), song("Che Guaio L'Amore", "Seltsam"))).artist);
    }

    @Test public void resolvesUndelimitedTranscriptDeliveredByGeminiInTheCarSimulator() {
        SearchRequest match = MetadataMatcher.select("che guaio l'amore salesman",
            Arrays.asList(song("Salesman", "The Monkees"), song("Che Guaio L'Amore", "Seltsam")));
        assertNotNull(match);
        assertEquals("Seltsam", match.artist);
    }
    @Test public void originalAmazonSearchPreservesEditionAndArtist() {
        SearchRequest bare = SearchRequest.from("I'm So Sorry live Imagine Dragons", "", "");
        LiveRecording parsed = LiveRecording.parse(bare);
        assertNotNull(parsed);
        assertTrue(parsed.matches("I'm So Sorry", "Live in Vegas", "Imagine Dragons"));
        assertFalse(parsed.matches("I'm So Sorry", "Studio", "Imagine Dragons"));
        assertEquals(bare.query, parsed.localSearch().query);
        assertTrue(parsed.localSearch().originalSearch);
        assertNull(SearchRequest.from("music", "", ""));
        assertNotNull(SearchRequest.from("Music", "Music", "Madonna"));
        LiveRecording live = LiveRecording.parse(SearchRequest.from("Riproduci Hotel California live degli Eagles su Music Bridge", "", ""));
        assertNotNull(live);
        assertTrue(live.matches("Hotel California", "(Live On MTV, 1994)", "Eagles"));
        assertFalse(live.matches("Hotel California", "(2013 Remaster)", "Eagles"));
        assertFalse(live.matches("Hotel California", "(Live)", "Cover Band"));
        assertNull(LiveRecording.parse(SearchRequest.from("Hotel California live a Roma degli Eagles", "", "")));
        for (String phrase : Arrays.asList("Metti Bad Romance live a Roma di Lady Gaga su Music Bridge",
                "Metti Bad Romance Amazon Original di Lady Gaga su Music Bridge")) {
            SearchRequest request = SearchRequest.from(phrase, "", "");
            assertTrue(request.specificEdition());
            assertEquals(phrase.substring(6, phrase.indexOf(" su Music Bridge")), request.originalForAmazon().query);
            assertTrue(request.originalForAmazon().originalSearch);
        }
        assertEquals("Unknown song Seltsam", SearchRequest.from("Unknown song", "Unknown song", "Seltsam").originalForAmazon().query);
    }
    @Test public void weakOrAmbiguousCatalogMatchUsesAmazonButSeltsamStillMatches() {
        CatalogQuery query = new CatalogQuery(SearchRequest.from("Che guaio l'amore di Seltz Men", "", ""));
        java.util.List<SearchRequest> songs = Arrays.asList(song("Che Guaio L'Amore", "Seltsam"), song("Che Guaio", "Elsa"));
        assertTrue(MusicLink.convincing(query, MetadataMatcher.rank(query, songs), songs));
        query = new CatalogQuery(SearchRequest.from("Bad Romance", "", ""));
        songs = Arrays.asList(song("Bad Romance", "Lady Gaga"), song("Bad Romance", "Other Artist"));
        assertFalse(MusicLink.convincing(query, MetadataMatcher.rank(query, songs), songs));
    }

    @Test public void noCatalogStillForwardsCurrentRequestAndNoOldMetadata() {
        SearchRequest search = SearchRequest.from("Metti Che Guaio L'Amore di Seltz Men", "Bad Romance", "Lady Gaga").bestEffort();
        assertEquals("Che Guaio L'Amore Seltz Men", search.query);
        assertEquals("Che Guaio L'Amore", search.title);
        assertEquals("Seltz Men", search.artist);
        assertEquals("Che Guaio L'Amore Seltz Men", SearchRequest.from("Metti Che Guaio L'Amore Seltz Men", "", "").bestEffort().query);
        assertNull(SearchRequest.from("Metti", "", ""));
        assertNull(SearchRequest.from("!? ", "", ""));
    }
}
