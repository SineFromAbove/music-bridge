package io.github.sinefromabove.musicbridge;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class MetadataMatcherTest {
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
}
