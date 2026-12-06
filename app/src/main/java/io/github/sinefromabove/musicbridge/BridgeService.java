package io.github.sinefromabove.musicbridge;

import android.app.PendingIntent;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.os.ResultReceiver;
import android.net.Uri;
import android.provider.MediaStore;
import androidx.media.MediaBrowserServiceCompat;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Exposes an independent car media provider and delegates to Amazon's active session. */
public final class BridgeService extends MediaBrowserServiceCompat {
    private static final String AMAZON = AmazonBrowserConnection.PACKAGE;
    private static final String ROOT = "music_bridge_root";
    private static final String HELP = "voice_search_help";
    private static final long SEARCH_ACTIONS = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PLAY_FROM_SEARCH
        | PlaybackState.ACTION_PLAY_FROM_MEDIA_ID | PlaybackState.ACTION_PREPARE_FROM_SEARCH;
    private static final long FORWARDED_ACTIONS = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
        | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP | PlaybackState.ACTION_SKIP_TO_NEXT
        | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaSessionCompat session;
    private MediaController amazon;
    private SharedPreferences prefs;
    private String lastSnapshot = "";
    private final RequestRegistry requests = new RequestRegistry();
    private final MetadataResolver resolver = new MetadataResolver();
    private final ThreadPoolExecutor lookupExecutor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
        new LinkedBlockingQueue<>(1), new ThreadPoolExecutor.DiscardOldestPolicy());
    private Future<?> lookupTask;
    private PersonalKey personalKey;
    private final SharedPreferences.OnSharedPreferenceChangeListener keyListener =
        (preferences, name) -> { if (name == null || "value".equals(name)) cancelPending(); };
    private AmazonBrowserConnection coldConnection;
    private int requestSequence;
    private boolean destroyed;
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener = (preferences, key) -> {
        if ("onlineMetadata".equals(key) && !preferences.getBoolean(key, false)) {
            if (Looper.myLooper() == handler.getLooper()) cancelPending();
            else handler.post(() -> { if (!destroyed) cancelPending(); });
        }
    };
    private final MediaController.Callback amazonCallback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { mirror(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { mirror(); }
        @Override public void onSessionDestroyed() { detach(); attach(); }
    };
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            attach();
            if (coldConnection != null) coldConnection.poll(amazon);
            handler.postDelayed(this, coldConnection != null && coldConnection.waiting() ? 250 : 1500);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        personalKey = new PersonalKey(this);
        personalKey.preferences.registerOnSharedPreferenceChangeListener(keyListener);
        prefs = getSharedPreferences("probe", MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener);
        prefs.edit().remove("bridgePreparedQuery").remove("bridgePreparedTitle").remove("bridgePreparedArtist").apply();
        session = new MediaSessionCompat(this, "MusicBridge");
        session.setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS | MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setSessionActivity(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        session.setCallback(new MediaSessionCompat.Callback() {
            @Override public void onCommand(String command, Bundle extras, ResultReceiver receiver) {
                record("Ricevuto COMMAND: " + command);
                super.onCommand(command, extras, receiver);
            }
            @Override public void onPrepare() { record("Ricevuto PREPARE senza ricerca (nessuna riproduzione avviata)"); }
            @Override public void onPlayFromUri(Uri uri, Bundle extras) {
                if (trustedCaller()) handleUri(uri, extras, false);
            }
            @Override public void onPrepareFromUri(Uri uri, Bundle extras) {
                if (trustedCaller()) handleUri(uri, extras, true);
            }
            @Override public void onPrepareFromMediaId(String mediaId, Bundle extras) {
                if (!trustedCaller()) return;
                record("Ricevuto PREPARE_FROM_MEDIA_ID: " + mediaId);
                SearchRequest selected = requests.consume(mediaId, SystemClock.elapsedRealtime());
                cancelPending();
                requests.prepare(selected, SystemClock.elapsedRealtime());
                if (selected == null) failure(R.string.error_request);
            }
            @Override public void onPlayFromSearch(String query, Bundle extras) {
                if (trustedCaller()) forward(query, extras);
            }
            @Override public void onPrepareFromSearch(String query, Bundle extras) {
                if (!trustedCaller()) return;
                // Preparation must not start playback. Preserve the request for a subsequent onPlay.
                cancelPending();
                requests.prepare(request(query, extras), SystemClock.elapsedRealtime());
                record("Ricevuto PREPARE_FROM_SEARCH: " + query + " (nessuna riproduzione avviata)");
            }
            @Override public void onPlayFromMediaId(String mediaId, Bundle extras) {
                if (!trustedCaller()) return;
                record("Ricevuto PLAY_FROM_MEDIA_ID: " + mediaId);
                SearchRequest selected = requests.consume(mediaId, SystemClock.elapsedRealtime());
                if (selected == null) {
                    cancelPending();
                    requests.clearPrepared();
                    failure(R.string.error_request);
                } else forward(selected.query, bundle(selected));
            }
            @Override public void onPlay() {
                if (!trustedCaller()) return;
                record("Ricevuto PLAY senza ricerca");
                SearchRequest prepared = requests.takePrepared(SystemClock.elapsedRealtime());
                if (prepared != null) forward(prepared.query, bundle(prepared));
                else { cancelPending(); failure(R.string.error_request); }
            }
            @Override public void onPause() { if (trustedCaller()) { requests.clearPrepared(); cancelPending(); if (target()) amazon.getTransportControls().pause(); } }
            @Override public void onStop() { if (trustedCaller()) { requests.clearPrepared(); cancelPending(); if (target()) amazon.getTransportControls().stop(); } }
            @Override public void onSkipToNext() { if (trustedCaller() && target()) amazon.getTransportControls().skipToNext(); }
            @Override public void onSkipToPrevious() { if (trustedCaller() && target()) amazon.getTransportControls().skipToPrevious(); }
            @Override public void onSeekTo(long position) { if (trustedCaller() && target()) amazon.getTransportControls().seekTo(position); }
        }, handler);
        setSessionToken(session.getSessionToken());
        session.setActive(true);
        publishState(new PlaybackState.Builder().setActions(SEARCH_ACTIONS).setState(PlaybackState.STATE_STOPPED, 0, 0).build());
        handler.post(poll);
    }

    @Override public BrowserRoot onGetRoot(String packageName, int uid, Bundle hints) {
        boolean allowed = permitted(packageName, uid);
        record("Connessione browser: " + packageName + " uid=" + uid + " / consentita=" + allowed);
        if (!allowed) return null;
        Bundle extras = new Bundle();
        extras.putBoolean("android.media.browse.SEARCH_SUPPORTED", true);
        return new BrowserRoot(ROOT, extras);
    }

    private boolean permitted(String name, int uid) {
        if (uid == Process.myUid() || uid == Process.SYSTEM_UID) return true;
        if (!"com.google.android.projection.gearhead".equals(name)
            && !"com.google.android.googlequicksearchbox".equals(name)
            && !"com.google.android.apps.bard".equals(name)
            && !"com.google.android.gms".equals(name)) return false;
        String[] packages = getPackageManager().getPackagesForUid(uid);
        if (packages != null) for (String item : packages) if (name.equals(item)) return true;
        return false;
    }

    private boolean trustedCaller() {
        androidx.media.MediaSessionManager.RemoteUserInfo caller = session.getCurrentControllerInfo();
        boolean allowed = permitted(caller.getPackageName(), caller.getUid());
        record("Comando media da " + caller.getPackageName() + " uid=" + caller.getUid() + " / consentito=" + allowed);
        return allowed;
    }

    @Override public void onLoadChildren(String parentId, Result<List<MediaBrowserCompat.MediaItem>> result) {
        record("Richiesto catalogo: " + parentId);
        if (!ROOT.equals(parentId)) { result.sendResult(Collections.emptyList()); return; }
        MediaDescriptionCompat description = new MediaDescriptionCompat.Builder().setMediaId(HELP)
            .setTitle(getString(R.string.car_help)).setSubtitle(getString(R.string.car_subtitle)).build();
        // No playable default: a generic PLAY or a catalog fallback must not choose the phone's test song.
        result.sendResult(Collections.singletonList(new MediaBrowserCompat.MediaItem(description, MediaBrowserCompat.MediaItem.FLAG_BROWSABLE)));
    }

    @Override public void onSearch(String query, Bundle extras, Result<List<MediaBrowserCompat.MediaItem>> result) {
        SearchRequest search = request(query, extras);
        record("Ricevuto BROWSER_SEARCH: query=" + query + "; titolo=" + string(extras, MediaStore.EXTRA_MEDIA_TITLE)
            + "; artista=" + string(extras, MediaStore.EXTRA_MEDIA_ARTIST));
        if (search == null) { result.sendResult(Collections.emptyList()); return; }
        String id = requests.add(search, SystemClock.elapsedRealtime());
        result.sendResult(Collections.singletonList(searchItem(id, search)));
    }

    @Override public void onLoadItem(String id, Result<MediaBrowserCompat.MediaItem> result) {
        SearchRequest search = requests.peek(id, SystemClock.elapsedRealtime());
        record("Richiesto media item: " + id + "; valido=" + (search != null));
        result.sendResult(search == null ? null : searchItem(id, search));
    }

    private MediaBrowserCompat.MediaItem searchItem(String id, SearchRequest search) {
        MediaDescriptionCompat description = new MediaDescriptionCompat.Builder().setMediaId(id)
            .setTitle(search.title.isEmpty() ? search.query : search.title)
            .setSubtitle(getString(R.string.request_amazon) + (search.artist.isEmpty() ? "" : " · " + search.artist)).build();
        // This is a request to Amazon, not a claim that its catalog has already been searched.
        return new MediaBrowserCompat.MediaItem(description, MediaBrowserCompat.MediaItem.FLAG_PLAYABLE);
    }

    private static SearchRequest request(String query, Bundle extras) {
        return SearchRequest.from(query, string(extras, MediaStore.EXTRA_MEDIA_TITLE), string(extras, MediaStore.EXTRA_MEDIA_ARTIST));
    }

    private static Bundle bundle(SearchRequest search) {
        Bundle extras = new Bundle();
        if (!search.title.isEmpty()) extras.putString(MediaStore.EXTRA_MEDIA_TITLE, search.title);
        if (!search.artist.isEmpty()) extras.putString(MediaStore.EXTRA_MEDIA_ARTIST, search.artist);
        return extras;
    }

    private void handleUri(Uri uri, Bundle extras, boolean prepare) {
        record("Ricevuto " + (prepare ? "PREPARE_FROM_URI" : "PLAY_FROM_URI") + ": "
            + (uri == null ? "null" : uri.getScheme() + "://" + uri.getHost() + uri.getPath()));
        String query = string(extras, android.app.SearchManager.QUERY);
        SearchRequest search = request(query, extras);
        if (search == null) {
            cancelPending();
            requests.clearPrepared();
            failure(R.string.error_request);
        } else if (prepare) { cancelPending(); requests.prepare(search, SystemClock.elapsedRealtime()); }
        else forward(search.query, bundle(search));
    }

    private static String string(Bundle bundle, String key) {
        if (bundle == null) return "";
        String value = bundle.getString(key);
        return value == null ? "" : value.trim();
    }

    private void forward(String rawQuery, Bundle incoming) {
        requests.clearPrepared();
        record("Ricevuto PLAY_FROM_SEARCH: query=" + rawQuery + "; titolo=" + string(incoming, MediaStore.EXTRA_MEDIA_TITLE)
            + "; artista=" + string(incoming, MediaStore.EXTRA_MEDIA_ARTIST));
        cancelPending();
        SearchRequest search = request(rawQuery, incoming);
        if (search == null) { failure(R.string.error_request); return; }
        final int sequence = requestSequence;
        LiveRecording live = LiveRecording.parse(search);
        if (live != null) {
            resolveLive(live, sequence);
            return;
        }
        if (search.specificEdition()) {
            deliver(search.originalForAmazon(), string(incoming, MediaStore.EXTRA_MEDIA_ALBUM));
            return;
        }
        if (personalKey.configured()) {
            resolveMusicLink(search, sequence);
            return;
        }
        final String album = search.title.isEmpty() || search.artist.isEmpty() ? "" : string(incoming, MediaStore.EXTRA_MEDIA_ALBUM);
        if (prefs.getBoolean("onlineMetadata", false) && (search.title.isEmpty() || search.artist.isEmpty()
            || prefs.getBoolean("correctStructuredMetadata", false))) {
            record("Identificazione metadati Apple: " + search.query);
            connecting();
            lookupTask = lookupExecutor.submit(() -> {
                try {
                    SearchRequest identified = resolver.resolve(search);
                    handler.post(() -> {
                        if (destroyed || sequence != requestSequence || !prefs.getBoolean("onlineMetadata", false)) return;
                        record("Identificato titolo=" + identified.title + "; artista=" + identified.artist);
                        boolean sameFields = SearchRequest.sameTitle(search.title, identified.title)
                            && SearchRequest.sameTitle(search.artist, identified.artist);
                        deliver(identified, sameFields ? album : "");
                    });
                } catch (Exception error) {
                    handler.post(() -> {
                        if (!destroyed && sequence == requestSequence) {
                            record("Ricerca diretta in Amazon dopo identificazione non disponibile: " + error.getClass().getSimpleName());
                            deliver(search.bestEffort(), album);
                        }
                    });
                }
            });
        } else deliver(search.bestEffort(), album);
    }

    private void resolveLive(LiveRecording live, int sequence) {
        boolean useDeezer = personalKey.configured();
        boolean italian = "it".equals(getResources().getConfiguration().getLocales().get(0).getLanguage());
        connecting();
        lookupTask = lookupExecutor.submit(() -> {
            SearchRequest found = null;
            if (useDeezer) {
                try { found = new MusicLink().deezerLive(live); }
                catch (Exception unavailable) { /* Continue with the Amazon catalog. */ }
            }
            if (found == null && italian && !Thread.currentThread().isInterrupted()) {
                try { found = AmazonLiveSearch.lookup(live); }
                catch (java.io.IOException unavailable) { /* Hand the original live search to Amazon. */ }
            }
            SearchRequest selected = found == null ? live.localSearch() : found;
            handler.post(() -> {
                if (!destroyed && sequence == requestSequence) deliver(selected, "");
            });
        });
    }

    private void resolveMusicLink(SearchRequest search, int sequence) {
        connecting();
        android.app.KeyguardManager keyguard = getSystemService(android.app.KeyguardManager.class);
        lookupTask = lookupExecutor.submit(() -> {
            try {
                boolean startedLocked = keyguard.isKeyguardLocked();
                MusicLink.Track track = new MusicLink().resolve(search, startedLocked ? null : personalKey);
                handler.post(() -> {
                    if (destroyed || sequence != requestSequence || !personalKey.configured()) return;
                    boolean locked = startedLocked || keyguard.isKeyguardLocked();
                    if (track.url == null || locked) {
                        String reason = locked ? "Telefono bloccato" : "MusicLink senza link Amazon";
                        record(track.song.originalSearch ? "Ricerca Amazon con richiesta originale: " + track.song.query
                            : reason + ": ricerca di " + track.song.title + " / " + track.song.artist);
                        deliver(track.song, "");
                        return;
                    }
                    try {
                        MediaMetadata before = amazon == null ? null : amazon.getMetadata();
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(track.url))
                            .setPackage(AMAZON).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        recordSubmission(track.song, before, "MusicLink");
                    } catch (RuntimeException unavailable) { failure(R.string.error_amazon); }
                });
            } catch (Exception error) {
                int message = error instanceof MusicLink.Problem ? ((MusicLink.Problem) error).message : R.string.ml_network;
                handler.post(() -> { if (!destroyed && sequence == requestSequence) failure(message); });
            }
        });
    }

    private void cancelPending() {
        requestSequence++;
        if (lookupTask != null) lookupTask.cancel(true);
        lookupTask = null;
        lookupExecutor.purge();
        if (coldConnection != null) coldConnection.close();
        coldConnection = null;
    }

    private void deliver(SearchRequest search, String album) {
        if (search == null || search.query.isEmpty()) { failure(R.string.error_request); return; }
        if (!sessionAccessGranted()) { failure(R.string.error_amazon); return; }
        attach();
        if (AmazonBrowserConnection.readyForSearch(amazon)) {
            submit(amazon, search, album, null);
            return;
        }
        record("Connessione al servizio multimediale Amazon per la prima richiesta");
        connecting();
        final int sequence = requestSequence;
        coldConnection = new AmazonBrowserConnection(this, handler, new AmazonBrowserConnection.Listener() {
            @Override public void onReady(MediaController controller, String mediaId) {
                if (destroyed || sequence != requestSequence) return;
                if (sessionAccessGranted()) submit(controller, search, album, mediaId);
                else { cancelPending(); failure(R.string.error_amazon); }
            }
            @Override public void onUnavailable() {
                if (destroyed || sequence != requestSequence) return;
                attach();
                if (sessionAccessGranted() && AmazonBrowserConnection.readyForSearch(amazon)) submit(amazon, search, album, null);
                else failure(R.string.error_amazon);
            }
            @Override public void onDiagnostic(String message) { record(message); }
            @Override public boolean canOpenSearchPage() {
                if (destroyed || sequence != requestSequence || !sessionAccessGranted()) return false;
                AmazonBrowserConnection pending = coldConnection;
                attach();
                pending.poll(amazon);
                return pending.waiting();
            }
        });
        coldConnection.start(search, searchExtras(search, album));
        handler.removeCallbacks(poll);
        handler.post(poll);
    }

    private boolean sessionAccessGranted() {
        return getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(
            new ComponentName(this, SessionAccess.class));
    }

    private void connecting() {
        publishState(new PlaybackState.Builder().setActions(SEARCH_ACTIONS | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_STOP)
            .setState(PlaybackState.STATE_CONNECTING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0).build());
    }

    private Bundle searchExtras(SearchRequest search, String album) {
        String title = search.title, artist = search.artist, query = search.query;
        Bundle extras = new Bundle();
        extras.putString(android.app.SearchManager.QUERY, query);
        extras.putString(MediaStore.EXTRA_MEDIA_FOCUS, title.isEmpty() ? "vnd.android.cursor.item/*" : "vnd.android.cursor.item/audio");
        if (!title.isEmpty()) extras.putString(MediaStore.EXTRA_MEDIA_TITLE, title);
        if (!artist.isEmpty()) extras.putString(MediaStore.EXTRA_MEDIA_ARTIST, artist);
        if (!album.isEmpty()) extras.putString(MediaStore.EXTRA_MEDIA_ALBUM, album);
        return extras;
    }

    private void submit(MediaController controller, SearchRequest search, String album, String mediaId) {
        try {
            MediaMetadata before = controller.getMetadata();
            if (mediaId == null) controller.getTransportControls().playFromSearch(search.query, searchExtras(search, album));
            else controller.getTransportControls().playFromMediaId(mediaId, searchExtras(search, album));
            recordSubmission(search, before, mediaId == null ? "sessione Amazon" : "brano del catalogo Amazon");
        } catch (RuntimeException error) { record("Inoltro: " + error.getClass().getSimpleName()); failure(R.string.error_amazon); }
    }

    private void recordSubmission(SearchRequest search, MediaMetadata before, String route) {
        String baseline = before == null ? "nessuno" : String.valueOf(before.getString(MediaMetadata.METADATA_KEY_MEDIA_ID))
            + "|" + before.getString(MediaMetadata.METADATA_KEY_TITLE) + "|" + before.getString(MediaMetadata.METADATA_KEY_ARTIST);
        prefs.edit().putString("requestedTitle", search.title.isEmpty() ? search.query : search.title)
            .putString("requestedArtist", search.artist).putString("baseline", baseline)
            .putString("lastObservation", "").putLong("requestedAt", System.currentTimeMillis())
            .putBoolean("submitted", true).putLong("bridgeForwardCount", prefs.getLong("bridgeForwardCount", 0) + 1).apply();
        record("Inoltro (" + route + "): " + search.query + ". Esito non ancora verificato.");
    }

    private boolean target() {
        attach();
        if (amazon != null) return true;
        failure(R.string.error_amazon);
        return false;
    }

    private void attach() {
        MediaController candidate = null;
        int bestPriority = -1;
        try {
            MediaSessionManager manager = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            for (MediaController item : manager.getActiveSessions(new ComponentName(this, SessionAccess.class))) {
                if (!AMAZON.equals(item.getPackageName())) continue;
                PlaybackState state = item.getPlaybackState();
                int priority = 0;
                if (state != null) {
                    if ((state.getActions() & PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0) priority += 4;
                    if (state.getState() == PlaybackState.STATE_PLAYING) priority += 2;
                    else if (state.getState() != PlaybackState.STATE_NONE) priority++;
                }
                if (priority > bestPriority) { candidate = item; bestPriority = priority; }
            }
        } catch (SecurityException ignored) {}
        if (candidate == null) {
            if (amazon != null) {
                detach(); session.setMetadata(null);
                failure(R.string.error_amazon);
            }
            return;
        }
        if (amazon != null && amazon.getSessionToken().equals(candidate.getSessionToken())) return;
        detach(); amazon = candidate; amazon.registerCallback(amazonCallback, handler); mirror();
    }

    private void detach() { if (amazon != null) amazon.unregisterCallback(amazonCallback); amazon = null; }

    private void mirror() {
        if (amazon == null) return;
        MediaMetadata metadata = amazon.getMetadata();
        PlaybackState state = amazon.getPlaybackState();
        session.setMetadata(MediaMetadataCompat.fromMediaMetadata(metadata));
        if (state != null) publishState(new PlaybackState.Builder()
            .setState(state.getState(), state.getPosition(), state.getPlaybackSpeed(), state.getLastPositionUpdateTime())
            .setBufferedPosition(state.getBufferedPosition()).setErrorMessage(state.getErrorMessage())
            .setActions((state.getActions() & FORWARDED_ACTIONS) | SEARCH_ACTIONS).build());
        String snapshot = (metadata == null ? "metadati assenti" : metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            + " / " + metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)) + "; stato=" + (state == null ? "?" : state.getState());
        if (!snapshot.equals(lastSnapshot)) { lastSnapshot = snapshot; record("Amazon dichiara: " + snapshot); }
        if (coldConnection != null) coldConnection.poll(amazon);
    }

    private void failure(int resource) {
        String message = getString(resource);
        publishState(new PlaybackState.Builder().setActions(SEARCH_ACTIONS)
            .setState(PlaybackState.STATE_ERROR, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0)
            .setErrorMessage(message).build());
        record("Errore: " + message);
    }

    private void publishState(PlaybackState state) {
        session.setPlaybackState(PlaybackStateCompat.fromPlaybackState(state));
    }

    private void record(String message) {
        String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ITALY).format(new Date());
        String history = prefs.getString("log", "") + timestamp + "  [PONTE] " + message + "\n";
        if (history.length() > 45000) history = "[Rapporto precedente abbreviato]\n" + history.substring(history.length() - 40000);
        prefs.edit().putString("log", history).putString("bridgeStatus", message).apply();
    }

    @Override public void onDestroy() {
        personalKey.preferences.unregisterOnSharedPreferenceChangeListener(keyListener);
        prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener);
        destroyed = true; cancelPending(); lookupExecutor.shutdownNow();
        handler.removeCallbacksAndMessages(null); detach(); session.setActive(false); session.release(); super.onDestroy();
    }
}
