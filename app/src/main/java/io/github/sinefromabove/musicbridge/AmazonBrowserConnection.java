package io.github.sinefromabove.musicbridge;

import android.content.ComponentName;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.service.media.MediaBrowserService;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Restore Amazon's media session for one user-requested song. Main looper only. */
final class AmazonBrowserConnection {
    static final String PACKAGE = "com.amazon.mp3";
    private static final long SEARCH_PAGE_DELAY_MS = 2_000;
    private static final long SEARCH_PAGE_SETTLE_MS = 3_000;
    private static final long CONNECTION_TIMEOUT_MS = 10_000;
    private static final long STARTUP_HOLD_MS = 10_000;
    interface Listener {
        void onReady(MediaController controller, String mediaId);
        void onUnavailable();
        void onDiagnostic(String message);
        boolean canOpenSearchPage();
    }

    private final Context context;
    private final Handler handler;
    private final Listener listener;
    private final Deque<ComponentName> services = new ArrayDeque<>();
    private MediaBrowserCompat browser;
    private MediaController browserSession;
    private SearchRequest request;
    private Bundle searchExtras;
    private boolean finished;
    private boolean searchPageAttempted;
    private long idleSearchAllowedAt = Long.MAX_VALUE;
    private int attempt;

    AmazonBrowserConnection(Context context, Handler handler, Listener listener) {
        this.context = context;
        this.handler = handler;
        this.listener = listener;
    }

    void start(SearchRequest request, Bundle extras) {
        this.request = request;
        searchExtras = extras;
        Intent search = new Intent(MediaBrowserService.SERVICE_INTERFACE).setPackage(PACKAGE);
        for (ResolveInfo match : context.getPackageManager().queryIntentServices(search, 0)) {
            ServiceInfo info = match.serviceInfo;
            if (info != null && info.exported && PACKAGE.equals(info.packageName)
                && (info.permission == null || context.checkSelfPermission(info.permission) == PackageManager.PERMISSION_GRANTED)) {
                services.add(new ComponentName(info.packageName, info.name));
            }
        }
        handler.postDelayed(timeout, CONNECTION_TIMEOUT_MS);
        handler.postDelayed(openSearchPage, SEARCH_PAGE_DELAY_MS);
        if (services.isEmpty()) { handler.post(openSearchPage); return; }
        connectNext();
    }

    static boolean readyForSearch(MediaController controller) {
        PlaybackState state = controller == null ? null : controller.getPlaybackState();
        // Amazon can advertise PLAY_FROM_SEARCH while silently ignoring it on a placeholder STATE_NONE session.
        return state != null && state.getState() != PlaybackState.STATE_NONE
            && (state.getActions() & PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0;
    }

    private void connectNext() {
        if (finished) return;
        final int current = ++attempt;
        disconnect();
        ComponentName service = services.poll();
        // Even a refused browser bind can launch Amazon and restore its public, notification-authorized session.
        // Keep polling that session until the original request expires.
        if (service == null) {
            listener.onDiagnostic("In attesa della sessione pubblica dopo la connessione browser");
            handler.post(openSearchPage);
            return;
        }
        listener.onDiagnostic("Connessione a " + service.flattenToShortString());
        browser = new MediaBrowserCompat(context, service, new MediaBrowserCompat.ConnectionCallback() {
            @Override public void onConnected() {
                if (finished || current != attempt) return;
                handler.removeCallbacks(nextService);
                try {
                    browserSession = new MediaController(context, (MediaSession.Token)browser.getSessionToken().getToken());
                    PlaybackState state = browserSession.getPlaybackState();
                    listener.onDiagnostic("Browser connesso, stato=" + (state == null ? "?" : state.getState())
                        + ", azioni=" + (state == null ? 0 : state.getActions()));
                    poll(null);
                    if (!finished) searchCatalog(current);
                } catch (IllegalStateException | SecurityException error) { connectNext(); }
            }
            @Override public void onConnectionFailed() {
                if (!finished && current == attempt) { listener.onDiagnostic("Connessione browser rifiutata"); connectNext(); }
            }
            @Override public void onConnectionSuspended() {
                if (!finished && current == attempt) { listener.onDiagnostic("Connessione browser sospesa"); connectNext(); }
            }
        }, null);
        try {
            if (!services.isEmpty()) handler.postDelayed(nextService, 2_500);
            browser.connect();
        } catch (IllegalStateException | SecurityException error) { connectNext(); }
    }

    void poll(MediaController activeSession) {
        if (finished) return;
        if (readyForSearch(activeSession)) submit(activeSession, null);
        else if (readyForSearch(browserSession)) submit(browserSession, null);
        else if (activeSession != null && SystemClock.elapsedRealtime() >= idleSearchAllowedAt) {
            PlaybackState state = activeSession.getPlaybackState();
            if (state != null && state.getState() == PlaybackState.STATE_NONE
                && (state.getActions() & PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0) {
                listener.onDiagnostic("Tentativo unico via SEARCH sulla sessione ancora vuota dopo la richiesta di apertura della ricerca Amazon");
                submit(activeSession, null);
            }
        }
    }

    private void searchCatalog(int current) {
        browser.search(request.query, searchExtras, new MediaBrowserCompat.SearchCallback() {
            @Override public void onSearchResult(String query, Bundle extras, List<MediaBrowserCompat.MediaItem> items) {
                if (finished || current != attempt) return;
                String id = choosePlayable(request, items);
                listener.onDiagnostic("Ricerca browser: " + (items == null ? 0 : items.size()) + " risultati, corrispondenza=" + (id != null));
                if (id != null) submit(browserSession, id);
                else tryNextAfterSearch();
            }
            @Override public void onError(String query, Bundle extras) {
                if (finished || current != attempt) return;
                listener.onDiagnostic("Ricerca catalogo non disponibile");
                tryNextAfterSearch();
            }
        });
    }

    private void tryNextAfterSearch() {
        if (!services.isEmpty()) connectNext();
        // Remain bound until the deadline, allowing Amazon to finish publishing a usable session.
    }

    static String choosePlayable(SearchRequest search, List<MediaBrowserCompat.MediaItem> items) {
        if (search.originalSearch || items == null || items.isEmpty()) return null;
        List<SearchRequest> songs = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        String titleOnlyId = null;
        for (int i = 0; i < Math.min(items.size(), 50); i++) {
            MediaBrowserCompat.MediaItem item = items.get(i);
            if (item == null || !item.isPlayable() || item.getMediaId() == null || item.getMediaId().isEmpty()) continue;
            MediaDescriptionCompat description = item.getDescription();
            String title = description.getTitle() == null ? "" : description.getTitle().toString();
            Bundle extras = description.getExtras();
            String artist = extras == null ? null : extras.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (artist == null || artist.isEmpty()) artist = description.getSubtitle() == null ? "" : description.getSubtitle().toString();
            if (artist.isEmpty() && titleOnlyId == null && SearchRequest.sameTitle(title, search.title.isEmpty() ? search.query : search.title)) {
                titleOnlyId = item.getMediaId();
            }
            SearchRequest candidate = SearchRequest.from(null, title, artist);
            if (candidate == null) continue;
            songs.add(candidate);
            ids.add(item.getMediaId());
        }
        SearchRequest best = MetadataMatcher.rank(new CatalogQuery(search), songs).song;
        if (best != null) for (int i = 0; i < songs.size(); i++) {
            SearchRequest song = songs.get(i);
            if (SearchRequest.sameTitle(song.title, best.title) && song.artist.equals(best.artist)) return ids.get(i);
        }
        return titleOnlyId;
    }

    private final Runnable nextService = this::connectNext;
    private final Runnable release = this::close;
    private final Runnable timeout = this::onTimeout;
    private final Runnable openSearchPage = this::openSearchPage;

    static Intent publicSearch(String country, String query) {
        String host = "IT".equalsIgnoreCase(country) ? "music.amazon.it" : "music.amazon.com";
        Uri url = new Uri.Builder().scheme("https").authority(host).appendPath("search").appendPath(query).build();
        return new Intent(Intent.ACTION_VIEW, url).setPackage(PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private void openSearchPage() {
        handler.removeCallbacks(openSearchPage);
        if (finished || searchPageAttempted || !listener.canOpenSearchPage()) return;
        searchPageAttempted = true;
        String country = context.getResources().getConfiguration().getLocales().get(0).getCountry();
        Intent page = publicSearch(country, request.query);
        if (page.resolveActivity(context.getPackageManager()) == null) {
            listener.onDiagnostic("Amazon non gestisce il link di ricerca; attendo la sessione pubblica");
            return;
        }
        try {
            context.startActivity(page);
            idleSearchAllowedAt = SystemClock.elapsedRealtime() + SEARCH_PAGE_SETTLE_MS;
            // Android can silently suppress a background launch. Only the subsequent session is evidence.
            listener.onDiagnostic("Richiesta ad Android l’apertura della ricerca Amazon; attendo la sessione");
        } catch (ActivityNotFoundException | SecurityException error) {
            listener.onDiagnostic("Apertura ricerca Amazon rifiutata: " + error.getClass().getSimpleName());
        }
    }

    boolean waiting() { return !finished; }

    private void onTimeout() {
        if (finished) return;
        if (readyForSearch(browserSession)) submit(browserSession, null);
        else { listener.onDiagnostic("Nessuna sessione pronta entro il termine"); unavailable(); }
    }

    private void submit(MediaController controller, String mediaId) {
        finished = true;
        handler.removeCallbacks(timeout);
        handler.removeCallbacks(nextService);
        handler.removeCallbacks(openSearchPage);
        // Keep a newly bound service alive long enough to act on the transport command.
        handler.postDelayed(release, STARTUP_HOLD_MS);
        listener.onReady(controller, mediaId);
    }

    private void unavailable() {
        close();
        listener.onUnavailable();
    }

    private void disconnect() {
        handler.removeCallbacks(nextService);
        if (browser != null) browser.disconnect();
        browser = null;
        browserSession = null;
    }

    void close() {
        finished = true;
        handler.removeCallbacks(timeout);
        handler.removeCallbacks(release);
        handler.removeCallbacks(openSearchPage);
        disconnect();
    }
}
