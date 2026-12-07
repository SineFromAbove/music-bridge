package io.github.sinefromabove.musicbridge;

import android.app.PendingIntent;
import android.app.NotificationManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.content.pm.ServiceInfo;
import android.os.Build;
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
import android.os.PowerManager;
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
    private Runnable lookupDeadline;
    private PersonalKey personalKey;
    private final SharedPreferences.OnSharedPreferenceChangeListener keyListener =
        (preferences, name) -> { if (name == null || "value".equals(name)) cancelPending(); };
    private AmazonBrowserConnection coldConnection;
    private SearchRequest awaitingPlayback;
    private LiveRecording requestedLive;
    private AmazonLiveSearch.Track amazonTrack;
    private final android.util.LruCache<String, String> sessionIds = new android.util.LruCache<>(50);
    private boolean liveRequest(SearchRequest search) {
        return requestedLive != null || LiveRecording.hasLiveMarker(search.title.isEmpty() ? search.query : search.title);
    }
    private static String recordingKey(String title, String artist) {
        return MetadataMatcher.key(title) + "|" + MetadataMatcher.key(artist);
    }
    private PowerManager.WakeLock requestWakeLock;
    private boolean foregroundRequest;
    private boolean requestInProgress;
    private final Runnable requestExpired = () -> { cancelPending(); failure(R.string.error_amazon); };
    private boolean allowCatalogRetry;
    private String pendingCachedId;
    private boolean mayStartSelectedAsin;
    private String selectedAsin;
    private boolean triedAlternateAsin;
    private String rejectedCachedId;
    private long observedBuffer = -1;
    private final Runnable verificationDeadline = this::verifyAfterDelay;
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
        requestWakeLock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MusicBridge:SongRequest");
        requestWakeLock.setReferenceCounted(false);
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
                else if (requestInProgress) record("PLAY senza titolo ignorato durante la ricerca in corso");
                else { cancelPending(); failure(R.string.error_request); }
            }
            @Override public void onPause() { if (trustedCaller()) { requests.clearPrepared(); cancelPending(); if (target()) amazon.getTransportControls().pause(); } }
            @Override public void onStop() { if (trustedCaller()) { requests.clearPrepared(); cancelPending(); if (target()) amazon.getTransportControls().stop(); } }
            @Override public void onSkipToNext() { if (trustedCaller() && target()) { cancelPending(); amazon.getTransportControls().skipToNext(); } }
            @Override public void onSkipToPrevious() { if (trustedCaller() && target()) { cancelPending(); amazon.getTransportControls().skipToPrevious(); } }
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
        record("Ricevuto PLAY_FROM_SEARCH: query=" + rawQuery + "; titolo=" + string(incoming, MediaStore.EXTRA_MEDIA_TITLE)
            + "; artista=" + string(incoming, MediaStore.EXTRA_MEDIA_ARTIST));
        if ((rawQuery == null || rawQuery.trim().isEmpty()) && string(incoming, MediaStore.EXTRA_MEDIA_TITLE).isEmpty()) {
            record("Ricerca vuota ignorata");
            return;
        }
        requests.clearPrepared();
        cancelPending();
        SearchRequest search = request(rawQuery, incoming);
        if (search == null) { failure(R.string.error_request); return; }
        beginRequestWork();
        final int sequence = requestSequence;
        LiveRecording live = LiveRecording.parse(search);
        if (live != null) {
            requestedLive = live;
            limitLookup(live.localSearch(), 10000);
            resolveLive(live, sequence);
            return;
        }
        if (search.specificEdition()) {
            deliver(search.originalForAmazon(), string(incoming, MediaStore.EXTRA_MEDIA_ALBUM));
            return;
        }
        if (personalKey.configured()) {
            boolean locked = getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
            limitLookup(search.originalForAmazon(), locked ? 8000 : 24000);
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
                try {
                    AmazonLiveSearch.Track track = AmazonLiveSearch.lookup(live);
                    if (track != null) {
                        found = track.song;
                        handler.post(() -> { if (sequence == requestSequence) amazonTrack = track; });
                    }
                }
                catch (java.io.IOException unavailable) { /* Hand the original live search to Amazon. */ }
            }
            SearchRequest selected = found == null ? live.localSearch() : found;
            handler.post(() -> {
                if (!destroyed && sequence == requestSequence) {
                    record("Ricerca live: " + selected.query);
                    deliver(selected, "");
                }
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
                    } catch (RuntimeException unavailable) { deliver(track.song, ""); }
                });
            } catch (Exception error) {
                int message = error instanceof MusicLink.Problem ? ((MusicLink.Problem) error).message : R.string.ml_network;
                handler.post(() -> {
                    if (destroyed || sequence != requestSequence) return;
                    record(getString(message) + " · Ricerca diretta in Amazon");
                    deliver(search.originalForAmazon(), "");
                });
            }
        });
    }

    private void limitLookup(SearchRequest fallback, long timeoutMs) {
        lookupDeadline = () -> {
            LiveRecording live = requestedLive;
            cancelPending();
            requestedLive = live;
            beginRequestWork();
            record("Tempo di ricerca nel catalogo esaurito. Inoltro ad Amazon: " + fallback.query);
            deliver(fallback, "");
        };
        handler.postDelayed(lookupDeadline, timeoutMs);
    }

    private void clearLookupDeadline() {
        if (lookupDeadline != null) handler.removeCallbacks(lookupDeadline);
        lookupDeadline = null;
    }

    private void cancelPending() {
        requestSequence++;
        mayStartSelectedAsin = false;
        selectedAsin = null;
        triedAlternateAsin = false;
        pendingCachedId = null;
        rejectedCachedId = null;
        requestedLive = null;
        amazonTrack = null;
        endRequestWork();
        clearLookupDeadline();
        awaitingPlayback = null;
        handler.removeCallbacks(verificationDeadline);
        if (lookupTask != null) lookupTask.cancel(true);
        lookupTask = null;
        lookupExecutor.purge();
        if (coldConnection != null) coldConnection.close();
        coldConnection = null;
    }

    private void deliver(SearchRequest search, String album) {
        clearLookupDeadline();
        if (search == null || search.query.isEmpty()) { failure(R.string.error_request); return; }
        if (!sessionAccessGranted()) { failure(R.string.error_amazon); return; }
        attach();
        // A paused or cached Amazon session can advertise search while the app is still asleep.
        // Bind for the lifetime of the command, including when a controller already exists.
        record("Connessione al servizio multimediale Amazon per la richiesta");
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
        extras.putString(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio");
        extras.putString(MediaStore.EXTRA_MEDIA_TITLE, title.isEmpty() ? query : title);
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
        } catch (RuntimeException error) {
            record("Inoltro: " + error.getClass().getSimpleName());
            if (pendingCachedId != null) retryWithoutCachedId(search);
            else failure(R.string.error_amazon);
        }
    }

    private void recordSubmission(SearchRequest search, MediaMetadata before, String route) {
        clearLookupDeadline();
        String baseline = before == null ? "nessuno" : String.valueOf(before.getString(MediaMetadata.METADATA_KEY_MEDIA_ID))
            + "|" + before.getString(MediaMetadata.METADATA_KEY_TITLE) + "|" + before.getString(MediaMetadata.METADATA_KEY_ARTIST);
        prefs.edit().putString("requestedTitle", search.title.isEmpty() ? search.query : search.title)
            .putString("requestedArtist", search.artist).putString("baseline", baseline)
            .putString("lastObservation", "").putLong("requestedAt", System.currentTimeMillis())
            .putBoolean("submitted", true).putLong("bridgeForwardCount", prefs.getLong("bridgeForwardCount", 0) + 1).apply();
        record("Inoltro (" + route + "): " + search.query + ". Esito non ancora verificato.");
        awaitingPlayback = search;
        allowCatalogRetry = true;
        observedBuffer = -1;
        handler.removeCallbacks(verificationDeadline);
        handler.postDelayed(verificationDeadline, 7000);
    }

    private static boolean matches(SearchRequest search, MediaMetadata metadata) {
        return metadata != null && search.matchesPlayback(metadata.getString(MediaMetadata.METADATA_KEY_TITLE),
            metadata.getString(MediaMetadata.METADATA_KEY_ARTIST));
    }

    private boolean confirmPlayback() {
        if (awaitingPlayback == null || amazon == null) return false;
        PlaybackState state = amazon.getPlaybackState();
        MediaMetadata metadata = amazon.getMetadata();
        if (state == null || state.getState() != PlaybackState.STATE_PLAYING || !matches(awaitingPlayback, metadata)) return false;
        String id = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);
        if (id != null && !id.isEmpty() && !id.equals(rejectedCachedId) && liveRequest(awaitingPlayback)) {
            sessionIds.put(recordingKey(metadata.getString(MediaMetadata.METADATA_KEY_TITLE),
                metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)), id);
        }
        awaitingPlayback = null;
        pendingCachedId = null;
        handler.removeCallbacks(verificationDeadline);
        record("Riproduzione confermata: " + metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            + " / " + metadata.getString(MediaMetadata.METADATA_KEY_ARTIST));
        endRequestWork();
        return true;
    }

    private void verifyAfterDelay() {
        if (awaitingPlayback == null || confirmPlayback()) return;
        SearchRequest search = awaitingPlayback;
        PlaybackState state = amazon == null ? null : amazon.getPlaybackState();
        MediaMetadata metadata = amazon == null ? null : amazon.getMetadata();
        boolean expectedTrack = matches(search, metadata);
        if (mayStartSelectedAsin && expectedTrack && state != null && state.getState() == PlaybackState.STATE_PAUSED
            && (state.getActions() & PlaybackState.ACTION_PLAY) != 0 && sessionAccessGranted()) {
            mayStartSelectedAsin = false;
            try {
                amazon.getTransportControls().play();
                record("ASIN live selezionato ma in pausa. Avvio della registrazione verificata.");
                handler.postDelayed(verificationDeadline, 7000);
                return;
            } catch (RuntimeException unavailable) { record("Avvio del live selezionato non accettato"); }
        }
        if (selectedAsin != null && !triedAlternateAsin && requestedLive != null && expectedTrack
            && state != null && state.getState() == PlaybackState.STATE_PAUSED && sessionAccessGranted()) {
            triedAlternateAsin = true;
            record("Edizione live selezionata ma ancora in pausa. Cerco un’altra traccia live verificata.");
            lookupLiveLink(search, requestSequence, requestedLive, selectedAsin);
            return;
        }
        if (state != null && loading(state.getState()) && state.getBufferedPosition() > observedBuffer
            && (pendingCachedId == null || expectedTrack)) {
            observedBuffer = state.getBufferedPosition();
            record("Amazon sta caricando, buffer=" + observedBuffer);
            handler.postDelayed(verificationDeadline, 7000);
            return;
        }
        if (pendingCachedId != null) {
            retryWithoutCachedId(search);
            return;
        }
        // Gemini may leave the preceding song paused while waiting for the new request.
        boolean previousPaused = state != null && state.getState() == PlaybackState.STATE_PAUSED
            && liveRequest(search) && !expectedTrack;
        if (!allowCatalogRetry || state == null || !(recoverable(state.getState()) || previousPaused)
            || !sessionAccessGranted()) {
            awaitingPlayback = null;
            failure(liveRequest(search) ? R.string.live_unconfirmed : R.string.error_amazon);
            return;
        }
        allowCatalogRetry = false;
        String knownId = sessionIds.get(recordingKey(search.title, search.artist));
        if (liveRequest(search) && knownId != null && (state.getActions() & PlaybackState.ACTION_PLAY_FROM_MEDIA_ID) != 0) {
            record("Recupero live tramite ID della sessione Amazon");
            pendingCachedId = knownId;
            submit(amazon, search, "", knownId);
            allowCatalogRetry = false;
            return;
        }
        if (coldConnection != null) coldConnection.close();
        record("Brano non confermato. Cerco un risultato riproducibile nel catalogo Amazon: " + search.query);
        final int sequence = requestSequence;
        coldConnection = new AmazonBrowserConnection(this, handler, new AmazonBrowserConnection.Listener() {
            @Override public void onReady(MediaController controller, String mediaId) {
                if (sequence == requestSequence && awaitingPlayback == search && !confirmPlayback()
                    && sessionAccessGranted() && mediaId != null) {
                    submit(controller, search, "", mediaId);
                    allowCatalogRetry = false;
                }
            }
            @Override public void onUnavailable() {
                if (sequence == requestSequence && awaitingPlayback == search && !confirmPlayback()) {
                    if (liveRequest(search)) {
                        recoverLiveLink(search, sequence);
                        return;
                    }
                    if (sessionAccessGranted() && AmazonBrowserConnection.readyForSearch(amazon)) {
                        PlaybackState state = amazon.getPlaybackState();
                        if (state != null && recoverable(state.getState())) {
                            record("Catalogo Amazon non disponibile. Secondo e ultimo inoltro: " + search.query);
                            submit(amazon, search, "", null);
                            allowCatalogRetry = false;
                            return;
                        }
                    }
                    awaitingPlayback = null;
                    failure(R.string.error_amazon);
                }
            }
            @Override public void onDiagnostic(String message) { record(message); }
            @Override public boolean canOpenSearchPage() { return false; }
        });
        coldConnection.start(search, searchExtras(search, ""), true);
    }

    private void retryWithoutCachedId(SearchRequest search) {
        String key = recordingKey(search.title, search.artist);
        if (pendingCachedId.equals(sessionIds.get(key))) sessionIds.remove(key);
        rejectedCachedId = pendingCachedId;
        pendingCachedId = null;
        allowCatalogRetry = false;
        record("ID della sessione non confermato e scartato. Recupero con ASIN live verificato.");
        if (sessionAccessGranted()) recoverLiveLink(search, requestSequence);
        else {
            awaitingPlayback = null;
            failure(R.string.error_amazon);
        }
    }

    private void recoverLiveLink(SearchRequest search, int sequence) {
        LiveRecording live = requestedLive != null ? requestedLive : LiveRecording.exactRequest(search);
        if (amazonTrack != null || live == null ||
            !"it".equals(getResources().getConfiguration().getLocales().get(0).getLanguage())) {
            playLiveLink(amazonTrack);
            return;
        }
        lookupLiveLink(search, sequence, live, null);
    }

    private void lookupLiveLink(SearchRequest search, int sequence, LiveRecording live, String excludedAsin) {
        lookupTask = lookupExecutor.submit(() -> {
            AmazonLiveSearch.Track found = null;
            try { found = AmazonLiveSearch.lookup(live, excludedAsin); }
            catch (java.io.IOException unavailable) { /* Report the unresolved live request. */ }
            AmazonLiveSearch.Track track = found;
            handler.post(() -> {
                if (!destroyed && sequence == requestSequence && awaitingPlayback == search && !confirmPlayback())
                    playLiveLink(track);
            });
        });
    }

    private void playLiveLink(AmazonLiveSearch.Track track) {
        PlaybackState state = amazon == null ? null : amazon.getPlaybackState();
        if (track != null && sessionAccessGranted() && state != null
            && (state.getActions() & PlaybackState.ACTION_PLAY_FROM_URI) != 0) {
            try {
                Uri uri = Uri.parse("https://music.amazon.it/tracks/" + track.asin);
                amazon.getTransportControls().playFromUri(uri, searchExtras(track.song, ""));
                recordSubmission(track.song, amazon.getMetadata(), "URI del brano live Amazon");
                mayStartSelectedAsin = true;
                selectedAsin = track.asin;
                allowCatalogRetry = false;
                return;
            } catch (RuntimeException unavailable) { record("URI del live non accettato"); }
        }
        awaitingPlayback = null;
        failure(R.string.live_unconfirmed);
    }

    static boolean loading(int state) {
        return state == PlaybackState.STATE_BUFFERING || state == PlaybackState.STATE_CONNECTING;
    }

    static boolean recoverable(int state) {
        return state == PlaybackState.STATE_PLAYING || loading(state) || state == PlaybackState.STATE_ERROR;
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
                if (!foregroundRequest) failure(R.string.error_amazon);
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
        confirmPlayback();
        if (awaitingPlayback != null) {
            session.setMetadata(null);
            connecting();
        } else {
            session.setMetadata(MediaMetadataCompat.fromMediaMetadata(metadata));
        }
        if (awaitingPlayback == null && state != null) publishState(new PlaybackState.Builder()
            .setState(state.getState(), state.getPosition(), state.getPlaybackSpeed(), state.getLastPositionUpdateTime())
            .setBufferedPosition(state.getBufferedPosition()).setErrorMessage(state.getErrorMessage())
            .setActions((state.getActions() & FORWARDED_ACTIONS) | SEARCH_ACTIONS).build());
        String snapshot = (metadata == null ? "metadati assenti" : metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            + " / " + metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)) + "; stato=" + (state == null ? "?" : state.getState());
        if (!snapshot.equals(lastSnapshot)) { lastSnapshot = snapshot; record("Amazon dichiara: " + snapshot); }
        if (coldConnection != null) coldConnection.poll(amazon);
    }

    private void failure(int resource) {
        endRequestWork();
        String message = getString(resource);
        publishState(new PlaybackState.Builder().setActions(SEARCH_ACTIONS)
            .setState(PlaybackState.STATE_ERROR, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0)
            .setErrorMessage(message).build());
        record("Errore: " + message);
    }

    private void publishState(PlaybackState state) {
        session.setPlaybackState(PlaybackStateCompat.fromPlaybackState(state));
    }

    private void beginRequestWork() {
        requestInProgress = true;
        requestWakeLock.acquire(60000);
        handler.postDelayed(requestExpired, 58000);
        String channel = "song_requests";
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(channel, getString(R.string.request_amazon),
            NotificationManager.IMPORTANCE_LOW));
        Notification notice = new Notification.Builder(this, channel).setSmallIcon(R.drawable.ic_wave)
            .setContentTitle(getString(R.string.app_name)).setContentText(getString(R.string.request_amazon))
            .setOnlyAlertOnce(true).build();
        try {
            int type = Build.VERSION.SDK_INT >= 34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
                : ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE;
            startForegroundService(new Intent(this, BridgeService.class));
            startForeground(1, notice, type);
            foregroundRequest = true;
        } catch (IllegalStateException | SecurityException denied) {
            stopSelf();
            record("Priorità in primo piano non concessa: " + denied.getClass().getSimpleName());
        }
    }

    private void endRequestWork() {
        requestInProgress = false;
        handler.removeCallbacks(requestExpired);
        if (foregroundRequest) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            foregroundRequest = false;
        }
        if (requestWakeLock.isHeld()) requestWakeLock.release();
    }

    @Override public void onTimeout(int startId) {
        cancelPending();
        stopSelf(startId);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (!foregroundRequest) stopSelf(startId);
        return START_NOT_STICKY;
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
