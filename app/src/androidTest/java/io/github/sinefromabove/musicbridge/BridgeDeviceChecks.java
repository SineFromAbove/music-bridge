package io.github.sinefromabove.musicbridge;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.session.MediaControllerCompat;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** On-device integration checks. Only explicitly selected playback scenarios request music. */
public final class BridgeDeviceChecks extends Instrumentation {
    private MediaBrowserCompat browser;
    private MediaControllerCompat controller;
    private Context target;
    private SharedPreferences prefs;
    private final StringBuilder report = new StringBuilder();
    private String error;
    private Bundle options;

    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); options = arguments; start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        int code = Activity.RESULT_OK;
        try {
            target = getTargetContext();
            prefs = target.getSharedPreferences("probe", Context.MODE_PRIVATE);
            if (options != null && "true".equals(options.getString("playDuringSearch"))) {
                connect();
                verifyPlayDuringSearch();
                return;
            }
            verifyMusicLink();
            verifyGoogleVisibility();
            connect();
            runOnMainSync(() -> ColdSessionChecks.verify(target));
            note("OK: una sessione inattiva non scavalca la connessione per la prima richiesta");
            catalogHasNoPlayableDefault();
            rejectGenericPlay();
            rejectLegacyItem();
            if (options != null && "true".equals(options.getString("musiclinkFallback"))) {
                check(new PersonalKey(target).configured(), "Manca la chiave MusicLink sul telefono");
                if ("true".equals(options.getString("omitLink"))) {
                    MissingLinkResponse.install();
                    MediaController player = amazon();
                    if (player != null) {
                        player.getTransportControls().pause();
                        long until = SystemClock.elapsedRealtime() + 3000;
                        while (isPlaying(player) && SystemClock.elapsedRealtime() < until) SystemClock.sleep(100);
                        check(!isPlaying(player), "Amazon non ha messo in pausa il brano precedente");
                    }
                }
                verifyTrack("Che Guaio L'Amore", "Seltsam", false, "Che guaio l'amore di Seltz Men");
                if ("true".equals(options.getString("omitLink"))) {
                    if ("true".equals(options.getString("locked"))) {
                        check(!MissingLinkResponse.used && !MissingLinkResponse.requestedTrackDetails,
                            "Il percorso bloccato ha richiesto il link o i dettagli del brano");
                    } else check(MissingLinkResponse.used, "Risposta simulata non utilizzata");
                }
            } else if (options != null && options.containsKey("firstRequest")) {
                verifyFirstRequest(options.getString("firstRequest"));
            } else if (options != null && "true".equals(options.getString("commands"))) {
                check(amazon() != null, "No readable Amazon session");
                verifyTrack("Bad Romance", "Lady Gaga", false, "Music Bridge, mi fai sentire Bad Romance di Lady Gaga per favore?");
                verifyTrack("Poker Face", "Lady Gaga", false, "Spiele Poker Face von Lady Gaga auf Music Bridge");
                verifyTrack("Bad Romance", "Lady Gaga", false, "Joue «Bad Romance» de «Lady Gaga» sur Music Bridge");
            } else if (options != null && "true".equals(options.getString("playback"))) {
                if (amazon() == null) throw new AssertionError("Manca una sessione Amazon leggibile: aprire Amazon e abilitare accesso alle notifiche.");
                verifyTrack("Bad Romance", "Lady Gaga");
                verifyTrack("Poker Face", "Lady Gaga");
                verifyRawTrack("Bad Romance", "Lady Gaga");
                verifyRawTrack("Poker Face", "Lady Gaga");
            } else note("Prove audio non eseguite: specificare playback=true per abilitarle esplicitamente.");
            note("CONTROLLI COMPLETATI");
        } catch (Exception | AssertionError failure) {
            code = Activity.RESULT_CANCELED;
            note("ERRORE: " + failure);
        } finally {
            if (browser != null) runOnMainSync(() -> browser.disconnect());
            result.putString("stream", report.toString());
            finish(code, result);
        }
    }

    private void verifyPlayDuringSearch() {
        requireLockIfRequested();
        String query = "L'amore non mi basta live di Emma";
        long before = forwarded();
        runOnMainSync(() -> {
            controller.getTransportControls().playFromSearch(query, null);
            controller.getTransportControls().play();
        });
        long deadline = SystemClock.elapsedRealtime() + 58000;
        while (SystemClock.elapsedRealtime() < deadline) {
            String log = prefs.getString("log", "");
            int start = log.lastIndexOf("Ricevuto PLAY_FROM_SEARCH: query=" + query);
            String current = start < 0 ? "" : log.substring(start);
            MediaController player = amazon();
            MediaMetadata metadata = player == null ? null : player.getMetadata();
            if (forwarded() > before && current.contains("PLAY senza titolo ignorato durante la ricerca in corso")
                && current.contains("Riproduzione confermata:") && metadata != null && isPlaying(player)
                && SearchRequest.sameTitle("Emma", metadata.getString(MediaMetadata.METADATA_KEY_ARTIST))
                && SearchRequest.sameTitle("L'Amore Non Mi Basta - Live @ Roma 2026 (Amazon Music Original)",
                    metadata.getString(MediaMetadata.METADATA_KEY_TITLE))) {
                requireLockIfRequested();
                note("OK: PLAY senza titolo ignorato; Amazon riproduce il live di Emma.");
                return;
            }
            SystemClock.sleep(250);
        }
        throw new AssertionError("Manca la conferma del live dopo PLAY_FROM_SEARCH seguito da PLAY");
    }

    private static boolean isPlaying(MediaController player) {
        PlaybackState state = player.getPlaybackState();
        return state != null && state.getState() == PlaybackState.STATE_PLAYING;
    }

    private void verifyMusicLink() throws Exception {
        // Use the test APK's preferences so a user's saved key is untouched.
        PersonalKey key = new PersonalKey(getContext());
        try {
            key.save("test-token-one");
            check("test-token-one".equals(key.read()), "MusicLink key round trip");
            check(!key.preferences.getString("value", "").contains("test-token"), "MusicLink key stored in clear");
            String snapshot = key.savedValue();
            key.countRequest(snapshot);
            key.recordLimit(snapshot, null);
            check(key.rateLimited() && key.requestsThisMonth() == 1, "Monthly MusicLink limit");
            key.save("test-token-one");
            check(key.requestsThisMonth() == 1, "Saving the same key reset the counter");
            key.retryAfterUpgrade();
            check(!key.rateLimited(), "MusicLink retry after upgrade");
            key.save("test-token-two");
            key.countRequest(snapshot);
            check(key.requestsThisMonth() == 0, "Previous key affected new counter");
            check("test-token-two".equals(key.read()), "MusicLink replacement");
        } finally { key.remove(); }
        check(!key.configured(), "MusicLink removal");
        String code = "IT0002600001";
        org.json.JSONObject song = new org.json.JSONObject().put("isrc", code).put("type", "track")
            .put("platforms", new org.json.JSONObject().put("amazon_music",
                "https://music.amazon.it/albums/B000000001?trackAsin=B000000002"));
        org.json.JSONObject response = new org.json.JSONObject().put("data", new org.json.JSONArray().put(song));
        check("https://music.amazon.it/tracks/B000000002?do=play".equals(MusicLink.trackUrl(response, code)), "MusicLink track URL");
        try {
            MusicLink.trackUrl(response, "IT0002600002");
            throw new AssertionError("MusicLink accepted another recording");
        } catch (MusicLink.Problem expected) { check(expected.message == R.string.ml_missing, "Wrong error"); }
        song.remove("platforms");
        check(MusicLink.trackUrl(response, code) == null, "Missing Amazon link must trigger catalog search");
        check(MusicLink.amazonUrl("https://music.amazon.it/albums/B000000001") == null, "Album accepted");
        note("OK: MusicLink key storage, replacement, removal and recording selection");
    }

    private void connect() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        runOnMainSync(() -> {
            browser = new MediaBrowserCompat(target, new ComponentName(target, BridgeService.class), new MediaBrowserCompat.ConnectionCallback() {
                @Override public void onConnected() { ready.countDown(); }
                @Override public void onConnectionFailed() { error = "Connessione browser fallita"; ready.countDown(); }
                @Override public void onConnectionSuspended() { error = "Connessione browser sospesa"; ready.countDown(); }
            }, null);
            browser.connect();
        });
        check(ready.await(15, TimeUnit.SECONDS), "Timeout connessione browser");
        check(error == null, error);
        controller = new MediaControllerCompat(target, browser.getSessionToken());
        note("OK: browser collegato al provider reale");
        long readyUntil = SystemClock.elapsedRealtime() + 5000;
        while (!controller.isSessionReady() && SystemClock.elapsedRealtime() < readyUntil) SystemClock.sleep(50);
        check(controller.isSessionReady(), "Protocollo MediaSessionCompat incompleto: sessione non pronta");
        note("OK: protocollo MediaSessionCompat completo e sessione pronta");
    }

    private void verifyGoogleVisibility() throws Exception {
        int uid = target.getPackageManager().getPackageUid("com.google.android.googlequicksearchbox", 0);
        String[] packages = target.getPackageManager().getPackagesForUid(uid);
        boolean found = false;
        if (packages != null) for (String name : packages)
            if ("com.google.android.googlequicksearchbox".equals(name)) found = true;
        check(found, "Il ponte non riesce a verificare l'identità dell'app Google");
        note("OK: identità dell'app Google visibile e verificabile, uid=" + uid);
    }

    private void catalogHasNoPlayableDefault() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        runOnMainSync(() -> browser.subscribe(browser.getRoot(), new MediaBrowserCompat.SubscriptionCallback() {
            @Override public void onChildrenLoaded(String root, List<MediaBrowserCompat.MediaItem> children) {
                for (MediaBrowserCompat.MediaItem child : children) if (child.isPlayable()) error = "Il catalogo contiene ancora un brano predefinito riproducibile";
                ready.countDown();
            }
            @Override public void onError(String root) { error = "Caricamento catalogo fallito"; ready.countDown(); }
        }));
        check(ready.await(10, TimeUnit.SECONDS), "Timeout catalogo");
        check(error == null, error);
        note("OK: nessun brano salvato selezionabile come ripiego");
    }

    private long forwarded() { return prefs.getLong("bridgeForwardCount", 0); }

    private void rejectGenericPlay() {
        long before = forwarded();
        runOnMainSync(() -> controller.getTransportControls().play());
        SystemClock.sleep(1000);
        check(before == forwarded(), "PLAY generico ha inoltrato una ricerca");
        PlaybackStateCompatCheck();
        note("OK: PLAY senza ricerca viene rifiutato");
    }

    private void PlaybackStateCompatCheck() {
        check(controller.getPlaybackState() != null && controller.getPlaybackState().getState() == PlaybackState.STATE_ERROR,
            "Il ponte non ha segnalato la mancanza della ricerca");
    }

    private void rejectLegacyItem() {
        long before = forwarded();
        runOnMainSync(() -> controller.getTransportControls().playFromMediaId(
            "musicbridge://saved_request?title=Love+Drug&artist=Lady+Gaga", null));
        SystemClock.sleep(1000);
        check(before == forwarded(), "Un ID della vecchia versione ha inoltrato una ricerca");
        PlaybackStateCompatCheck();
        note("OK: ID salvato della versione precedente rifiutato");
    }

    private void verifyTrack(String title, String artist) throws Exception {
        verifyTrack(title, artist, true);
    }

    private void verifyFirstRequest(String scenario) throws Exception {
        check(prefs.getBoolean("onlineMetadata", false),
            "Questa prova verifica il catalogo online. Occorre il consenso nell’app.");
        MediaController initial = amazon();
        PlaybackState state = initial == null ? null : initial.getPlaybackState();
        check(state == null || state.getState() == PlaybackState.STATE_NONE
                || (state.getActions() & PlaybackState.ACTION_PLAY_FROM_SEARCH) == 0,
            "Amazon ha già una sessione utilizzabile. Questa prova richiede un avvio a freddo.");
        note("Prima richiesta: nessuna sessione Amazon utilizzabile; nessun avvio manuale.");
        if ("alternate".equals(scenario)) {
            verifyTrack("Bad Romance", "Lady Gaga", false, "Metti Bad Romance di Leidi Gaga");
        } else {
            check("true".equals(scenario), "firstRequest deve essere true o alternate");
            verifyTrack("Che Guaio L'Amore", "Seltsam", false, "Che guaio l'amore di Seltz Men");
        }
        note("Prima richiesta: titolo, artista e riproduzione confermati dai metadati Amazon.");
    }

    private void verifyRawTrack(String title, String artist) throws Exception {
        verifyTrack(title, artist, false);
    }

    private void verifyTrack(String title, String artist, boolean structured) throws Exception {
        verifyTrack(title, artist, structured, title + " " + artist);
    }

    private void verifyTrack(String title, String artist, boolean structured, String searchText) throws Exception {
        CountDownLatch found = new CountDownLatch(1);
        requireLockIfRequested();
        long startTime = SystemClock.elapsedRealtime();
        String[] id = new String[1];
        Bundle extras = new Bundle();
        if (structured) {
            extras.putString(MediaStore.EXTRA_MEDIA_TITLE, title);
            extras.putString(MediaStore.EXTRA_MEDIA_ARTIST, artist);
        }
        runOnMainSync(() -> browser.search(searchText, extras, new MediaBrowserCompat.SearchCallback() {
            @Override public void onSearchResult(String query, Bundle bundle, List<MediaBrowserCompat.MediaItem> items) {
                if (items == null || items.size() != 1) error = "La ricerca non restituisce una singola richiesta";
                else id[0] = items.get(0).getMediaId();
                found.countDown();
            }
            @Override public void onError(String query, Bundle bundle) { error = "Ricerca browser non supportata"; found.countDown(); }
        }));
        check(found.await(10, TimeUnit.SECONDS), "Timeout ricerca");
        check(error == null, error);
        check(id[0] != null && id[0].startsWith("musicbridge-search:"), "La ricerca restituisce un ID predefinito");
        long before = forwarded();
        runOnMainSync(() -> controller.getTransportControls().playFromMediaId(id[0], null));
        long until = SystemClock.elapsedRealtime() + 25_000;
        String last = "nessun metadato";
        while (SystemClock.elapsedRealtime() < until) {
            requireLockIfRequested();
            MediaController amazon = amazon();
            MediaMetadata metadata = amazon == null ? null : amazon.getMetadata();
            PlaybackState state = amazon == null ? null : amazon.getPlaybackState();
            if (metadata != null) {
                String actualTitle = metadata.getString(MediaMetadata.METADATA_KEY_TITLE);
                String actualArtist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST);
                last = actualTitle + " / " + actualArtist + "; stato=" + (state == null ? "?" : state.getState());
                if (forwarded() > before && state != null && state.getState() == PlaybackState.STATE_PLAYING
                    && SearchRequest.sameTitle(title, actualTitle)
                    && MainActivity.normalized(artist).equals(MainActivity.normalized(actualArtist == null ? "" : actualArtist))) {
                    note("Tempo dalla ricerca alla riproduzione osservata: " + (SystemClock.elapsedRealtime() - startTime) + " ms");
                    note("OK: ricerca " + (structured ? "strutturata" : "solo testo, come Gemini")
                        + " -> nuovo ID -> Amazon dichiara in riproduzione " + last);
                    return;
                }
            }
            SystemClock.sleep(500);
        }
        throw new AssertionError("Richiesto " + title + " / " + artist + "; osservato " + last);
    }

    private void requireLockIfRequested() {
        if (options == null || !"true".equals(options.getString("locked"))) return;
        android.app.KeyguardManager lock = target.getSystemService(android.app.KeyguardManager.class);
        check(lock.isDeviceLocked() && lock.isKeyguardLocked(), "Il telefono deve rimanere bloccato");
    }

    private MediaController amazon() {
        try {
            MediaSessionManager manager = (MediaSessionManager) target.getSystemService(Context.MEDIA_SESSION_SERVICE);
            for (MediaController item : manager.getActiveSessions(new ComponentName(target, SessionAccess.class)))
                if ("com.amazon.mp3".equals(item.getPackageName())) return item;
        } catch (SecurityException ignored) {}
        return null;
    }

    private static void check(boolean valid, String message) { if (!valid) throw new AssertionError(message); }
    private void note(String line) {
        report.append(line).append('\n');
        Bundle progress = new Bundle(); progress.putString("stream", line + "\n"); sendStatus(1, progress);
    }
}
