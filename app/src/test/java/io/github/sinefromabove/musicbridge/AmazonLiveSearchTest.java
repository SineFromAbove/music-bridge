package io.github.sinefromabove.musicbridge;

import org.jsoup.Jsoup;
import org.junit.Test;
import static org.junit.Assert.*;

public class AmazonLiveSearchTest {
    private static String listing(String title, String artist) {
        return "<div data-component-type='s-search-result'><h2><span>" + title + "</span></h2>" +
            "<div><span>di </span><span>" + artist + "</span></div><a href='?trackAsin=B012345678'>MP3</a></div>";
    }

    @Test public void preservesNamedLiveEditionDuringIdRecovery() {
        LiveRecording request = LiveRecording.exactRequest(SearchRequest.from(null, "Test Song (Live at Wembley)", "Example"));
        String wrong = listing("Test Song (Live in Paris)", "Example") + listing("Test Song (Live at Wembley)", "Another artist");
        assertNull(AmazonLiveSearch.select(request, Jsoup.parse(wrong)));
        assertNotNull(AmazonLiveSearch.select(request, Jsoup.parse(wrong + listing("Test Song (Live at Wembley)", "Example"))));
        assertNull(LiveRecording.exactRequest(SearchRequest.from(null, "Live and Let Die", "Example")));
    }

    @Test public void skipsUnplayableIdWhileKeepingLiveTitleAndArtistConstraints() {
        LiveRecording request = LiveRecording.parse(SearchRequest.from("Test Song live di Example", "", ""));
        String rejected = listing("Test Song (Live)", "Example");
        String wrong = listing("Test Song", "Example").replace("B012345678", "B000000002");
        String next = listing("Test Song (Live in Berlin)", "Example").replace("B012345678", "B000000003");
        assertNull(AmazonLiveSearch.select(request, Jsoup.parse(rejected + wrong), "B012345678"));
        assertEquals("B000000003", AmazonLiveSearch.select(request, Jsoup.parse(rejected + wrong + next), "B012345678").asin);
    }

    @Test public void prioritizesOriginalOnlyWhenTitleArtistAndLiveEditionAgree() {
        LiveRecording request = LiveRecording.parse(SearchRequest.from("Test Song live di Example", "", ""));
        String misses = listing("Test Song", "Example") + listing("Test Song - Live", "Different artist")
            + listing("Different Song - Live", "Example");
        assertNull(AmazonLiveSearch.select(request, Jsoup.parse(misses)));
        String original = "Test Song - Live at the Forum (Amazon Music Original)";
        String result = misses + listing("Test Song (Live at Wembley)", "Example") + listing(original, "Example");
        AmazonLiveSearch.Track found = AmazonLiveSearch.select(request, Jsoup.parse(result));
        assertEquals(original, found.song.title);
        assertEquals("B012345678", found.asin);
        assertNull(AmazonLiveSearch.select(request, Jsoup.parse(result.replace("trackAsin=", "albumAsin="))));
    }
}
