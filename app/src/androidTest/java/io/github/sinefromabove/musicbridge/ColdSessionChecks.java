package io.github.sinefromabove.musicbridge;

import android.content.Context;
import android.content.Intent;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;
import java.util.Arrays;

/** Exercises first-command dispatch with an inactive Android session and no audio or Amazon state changes. */
final class ColdSessionChecks {
    static void verify(Context context) {
        MediaSession idle = new MediaSession(context, "MusicBridgeColdSessionCheck");
        Handler handler = new Handler(Looper.getMainLooper());
        int[] deliveries = {0};
        AmazonBrowserConnection.Listener listener = new AmazonBrowserConnection.Listener() {
            @Override public void onReady(MediaController controller, String id) { deliveries[0]++; }
            @Override public void onUnavailable() { throw new AssertionError("Unexpected connection failure"); }
            @Override public void onDiagnostic(String message) {}
            @Override public boolean canOpenSearchPage() { throw new AssertionError("Unexpected search activity"); }
        };
        AmazonBrowserConnection waiting = new AmazonBrowserConnection(context, handler, listener);
        AmazonBrowserConnection cancelled = new AmazonBrowserConnection(context, handler, listener);
        try {
            PlaybackState.Builder state = new PlaybackState.Builder().setState(PlaybackState.STATE_NONE, 0, 0);
            idle.setPlaybackState(state.setActions(PlaybackState.ACTION_PLAY).build());
            waiting.poll(idle.getController());
            if (deliveries[0] != 0) throw new AssertionError("Generic PLAY cannot accept a song search");
            idle.setPlaybackState(state.setActions(PlaybackState.ACTION_PLAY_FROM_SEARCH).build());
            waiting.poll(idle.getController());
            if (deliveries[0] != 0) throw new AssertionError("An idle placeholder must not preempt the browser connection");
            idle.setPlaybackState(state.setState(PlaybackState.STATE_PAUSED, 0, 0).build());
            waiting.poll(idle.getController());
            waiting.poll(idle.getController());
            cancelled.close();
            cancelled.poll(idle.getController());
            if (deliveries[0] != 1) throw new AssertionError("A newly ready searchable session must receive one delivery");
            SearchRequest search = SearchRequest.from(null, "Che Guaio L'Amore", "Seltsam");
            String id = AmazonBrowserConnection.choosePlayable(search, Arrays.asList(
                item("folder", search.title, search.artist, MediaBrowserCompat.MediaItem.FLAG_BROWSABLE),
                item("other", "Poker Face", "Lady Gaga", MediaBrowserCompat.MediaItem.FLAG_PLAYABLE),
                item("song", search.title, search.artist, MediaBrowserCompat.MediaItem.FLAG_PLAYABLE)));
            if (!"song".equals(id)) throw new AssertionError("The chosen id must be the playable matching Amazon result");
            String phrase = "A/B & C? D#E";
            Intent page = AmazonBrowserConnection.publicSearch("IT", phrase);
            if (!Intent.ACTION_VIEW.equals(page.getAction()) || !AmazonBrowserConnection.PACKAGE.equals(page.getPackage())
                || !Arrays.asList("search", phrase).equals(page.getData().getPathSegments()) || page.getData().getQuery() != null
                || page.getData().getFragment() != null) throw new AssertionError("Only open the requested Amazon search page");
        } finally {
            waiting.close();
            cancelled.close();
            idle.release();
        }
    }

    private static MediaBrowserCompat.MediaItem item(String id, String title, String artist, int flags) {
        return new MediaBrowserCompat.MediaItem(new MediaDescriptionCompat.Builder()
            .setMediaId(id).setTitle(title).setSubtitle(artist).build(), flags);
    }
}
