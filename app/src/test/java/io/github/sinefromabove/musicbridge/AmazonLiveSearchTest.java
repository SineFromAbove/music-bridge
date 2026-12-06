package io.github.sinefromabove.musicbridge;

import org.jsoup.Jsoup;
import org.junit.Test;
import static org.junit.Assert.*;

public class AmazonLiveSearchTest {
    private static String listing(String title, String artist) {
        return "<div data-component-type='s-search-result'><h2><span>" + title + "</span></h2>" +
            "<div><span>di </span><span>" + artist + "</span></div><a href='?trackAsin=example'>MP3</a></div>";
    }

    @Test public void prioritizesOriginalOnlyWhenTitleArtistAndLiveEditionAgree() {
        LiveRecording request = LiveRecording.parse(SearchRequest.from("Test Song live di Example", "", ""));
        String misses = listing("Test Song", "Example") + listing("Test Song - Live", "Different artist")
            + listing("Different Song - Live", "Example");
        assertNull(AmazonLiveSearch.select(request, Jsoup.parse(misses)));
        String original = "Test Song - Live at the Forum (Amazon Music Original)";
        String result = misses + listing("Test Song (Live at Wembley)", "Example") + listing(original, "Example");
        assertEquals(original, AmazonLiveSearch.select(request, Jsoup.parse(result)).title);
    }
}
