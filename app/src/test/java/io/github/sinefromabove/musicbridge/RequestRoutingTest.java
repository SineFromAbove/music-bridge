package io.github.sinefromabove.musicbridge;

import org.junit.Test;
import static org.junit.Assert.*;

public class RequestRoutingTest {
    @Test public void contentAdvisoryIsNotPartOfTheTitle() {
        assertTrue(SearchRequest.sameTitle("Bad Romance", "Bad Romance [Explicit]"));
    }
    @Test public void alternateVersionsStayDistinct() {
        assertFalse(SearchRequest.sameTitle("Bad Romance", "Bad Romance (Live) [Explicit]"));
        assertFalse(SearchRequest.sameTitle("Bad Romance", "Bad Romance (Remix)"));
    }
    @Test public void missingMetadataCannotMatchAnEmptyRequest() {
        assertFalse(SearchRequest.sameTitle(null, null));
    }
    @Test public void voiceQueryBeatsConflictingStructuredSong() {
        SearchRequest r = SearchRequest.from("Bad Romance Lady Gaga", "Love Drug", "Lady Gaga");
        assertEquals("Bad Romance Lady Gaga", r.query);
        assertEquals("", r.title);
        assertEquals("", r.artist);
    }
    @Test public void emptySearchCannotBecomeAnArtistOrDefaultSong() {
        assertNull(SearchRequest.from(" ", "", "Lady Gaga"));
        assertNull(SearchRequest.from(null, null, null));
    }
    @Test public void structuredSearchWorksWithoutRawQuery() {
        SearchRequest r = SearchRequest.from(null, "Bad Romance", "Lady Gaga");
        assertEquals("Bad Romance Lady Gaga", r.query);
        assertEquals("Bad Romance", r.title);
    }
    @Test public void punctuationDifferencesDoNotDiscardUsefulFields() {
        SearchRequest r = SearchRequest.from("LoveDrug Lady Gaga", "Love Drug", "Lady Gaga");
        assertEquals("Love Drug", r.title);
    }
    @Test public void twoSearchesDoNotResolveToTheSameSavedSong() {
        RequestRegistry registry = new RequestRegistry();
        String first = registry.add(SearchRequest.from("Bad Romance Lady Gaga", "", ""), 1);
        String second = registry.add(SearchRequest.from("Shallow Lady Gaga", "", ""), 2);
        assertNotEquals(first, second);
        assertEquals("Shallow Lady Gaga", registry.consume(second, 3).query);
        assertEquals("Bad Romance Lady Gaga", registry.consume(first, 4).query);
    }
    @Test public void oldVersionSavedMediaIdsAreRejected() {
        RequestRegistry registry = new RequestRegistry();
        assertNull(registry.consume("saved_request", 1));
        assertNull(registry.consume("musicbridge://saved_request?title=Love+Drug&artist=Lady+Gaga", 1));
    }
    @Test public void mediaIdsAreOneUse() {
        RequestRegistry registry = new RequestRegistry();
        String id = registry.add(SearchRequest.from("Shallow", "", ""), 1);
        assertNotNull(registry.peek(id, 2));
        assertNotNull(registry.consume(id, 3));
        assertNull(registry.consume(id, 4));
    }
    @Test public void cachedSearchExpires() {
        RequestRegistry registry = new RequestRegistry();
        String id = registry.add(SearchRequest.from("Shallow", "", ""), 1);
        assertNull(registry.consume(id, RequestRegistry.TTL_MS + 2));
    }
    @Test public void preparedQueryIsSingleUseAndExpires() {
        RequestRegistry registry = new RequestRegistry();
        registry.prepare(SearchRequest.from("Shallow", "", ""), 1);
        assertEquals("Shallow", registry.takePrepared(2).query);
        assertNull(registry.takePrepared(3));
        registry.prepare(SearchRequest.from("Bad Romance", "", ""), 4);
        assertNull(registry.takePrepared(RequestRegistry.TTL_MS + 5));
    }
    @Test public void invalidPrepareClearsOldSearch() {
        RequestRegistry registry = new RequestRegistry();
        registry.prepare(SearchRequest.from("Shallow", "", ""), 1);
        registry.prepare(null, 2);
        assertNull(registry.takePrepared(3));
    }
    @Test public void restartCannotRestoreStaleSearch() {
        RequestRegistry before = new RequestRegistry();
        String id = before.add(SearchRequest.from("Shallow", "", ""), 1);
        before.prepare(SearchRequest.from("Bad Romance", "", ""), 1);
        RequestRegistry after = new RequestRegistry();
        assertNull(after.takePrepared(2));
        assertNull(after.consume(id, 2));
    }
}
