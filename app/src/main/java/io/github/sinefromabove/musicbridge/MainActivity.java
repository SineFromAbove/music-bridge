package io.github.sinefromabove.musicbridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.WindowInsets;
import android.widget.*;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.session.MediaControllerCompat;
import java.util.Locale;

/** Phone setup and an explicit test; voice requests never read the phone's test fields. */
public final class MainActivity extends Activity {
    private SharedPreferences prefs;
    private TextView now, status;
    private EditText title, artist;
    private MediaBrowserCompat browser;
    private String pendingQuery;
    private Bundle pendingExtras;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() { update(); handler.postDelayed(this, 1500); }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("probe", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        setContentView(scroll);
        TextView heading = text(root, getString(R.string.app_name) + " · " + BuildConfig.VERSION_NAME);
        heading.setTextSize(25);
        text(root, getString(R.string.intro));
        text(root, getString(R.string.setup));
        button(root, R.string.access_button, () -> new AlertDialog.Builder(this)
            .setTitle(R.string.access_button).setMessage(R.string.access_explanation)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.settings_button, (dialog, which) ->
                open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))).show());
        button(root, R.string.open_amazon, () -> {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.amazon.mp3");
            if (launch == null) Toast.makeText(this, R.string.install_amazon, Toast.LENGTH_LONG).show();
            else open(launch);
        });
        CheckBox metadata = new CheckBox(this);
        metadata.setText(R.string.metadata_option);
        metadata.setChecked(prefs.getBoolean("onlineMetadata", false));
        metadata.setOnCheckedChangeListener((view, checked) -> prefs.edit().putBoolean("onlineMetadata", checked).apply());
        root.addView(metadata);
        text(root, getString(R.string.metadata_explanation));
        text(root, getString(R.string.voice_phrase));
        text(root, getString(R.string.limitations));
        now = text(root, "");
        status = text(root, "");
        text(root, getString(R.string.manual_intro));
        title = field(root, R.string.title_hint);
        artist = field(root, R.string.artist_hint);
        button(root, R.string.test_button, this::test);
        button(root, R.string.share_report, () -> {
            String report = "Music Bridge " + BuildConfig.VERSION_NAME + "\n" + prefs.getString("log", "");
            new AlertDialog.Builder(this).setTitle(R.string.share_report).setMessage(R.string.report_warning)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.share_report, (dialog, which) -> startActivity(Intent.createChooser(
                    new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report),
                    getString(R.string.share_report)))).show();
        });
        button(root, R.string.clear_report, () -> {
            // Remove every saved diagnostic and last request, keeping only the explicit consent setting.
            boolean consent = prefs.getBoolean("onlineMetadata", false);
            prefs.edit().clear().putBoolean("onlineMetadata", consent).apply(); update();
        });
        button(root, R.string.documentation, () -> open(new Intent(Intent.ACTION_VIEW,
            Uri.parse("https://github.com/SineFromAbove/music-bridge"))));
        browser = new MediaBrowserCompat(this, new ComponentName(this, BridgeService.class),
            new MediaBrowserCompat.ConnectionCallback() {
                @Override public void onConnected() { sendPendingSearch(); }
            }, null);
        browser.connect();
        acceptSearchIntent(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent); acceptSearchIntent(intent);
    }
    private void acceptSearchIntent(Intent intent) {
        if (intent == null || !MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH.equals(intent.getAction())) return;
        // Preserve the phone search-intent route as well as the car media-session route.
        // Only the incoming request is used; manual form fields are never consulted.
        pendingQuery = intent.getStringExtra(android.app.SearchManager.QUERY);
        pendingExtras = new Bundle();
        for (String key : new String[]{MediaStore.EXTRA_MEDIA_TITLE, MediaStore.EXTRA_MEDIA_ARTIST, MediaStore.EXTRA_MEDIA_ALBUM}) {
            String value = intent.getStringExtra(key);
            if (value != null) pendingExtras.putString(key, value);
        }
        intent.setAction(null); // Do not replay a consumed request after activity recreation.
        sendPendingSearch();
    }
    private void sendPendingSearch() {
        if (pendingExtras == null || browser == null || !browser.isConnected()) return;
        Bundle extras = pendingExtras;
        String query = pendingQuery;
        pendingExtras = null; pendingQuery = null;
        new MediaControllerCompat(this, browser.getSessionToken()).getTransportControls().playFromSearch(query, extras);
    }

    private void open(Intent intent) {
        try { startActivity(intent); }
        catch (android.content.ActivityNotFoundException error) {
            Toast.makeText(this, R.string.no_activity, Toast.LENGTH_LONG).show();
        }
    }
    private TextView text(LinearLayout parent, String value) {
        TextView label = new TextView(this); label.setText(value); label.setTextSize(16);
        label.setPadding(0, 14, 0, 14); parent.addView(label); return label;
    }
    private EditText field(LinearLayout parent, int hint) {
        EditText input = new EditText(this); input.setHint(hint); input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT); parent.addView(input); return input;
    }
    private void button(LinearLayout parent, int label, Runnable action) {
        Button button = new Button(this); button.setText(label);
        button.setOnClickListener(view -> action.run()); parent.addView(button);
    }
    private void test() {
        String song = title.getText().toString().trim(), performer = artist.getText().toString().trim();
        if (song.isEmpty() || performer.isEmpty()) {
            Toast.makeText(this, R.string.require_fields, Toast.LENGTH_LONG).show(); return;
        }
        if (!browser.isConnected()) {
            Toast.makeText(this, R.string.bridge_unavailable, Toast.LENGTH_LONG).show(); return;
        }
        Bundle extras = new Bundle();
        extras.putString(MediaStore.EXTRA_MEDIA_TITLE, song);
        extras.putString(MediaStore.EXTRA_MEDIA_ARTIST, performer);
        try {
            new MediaControllerCompat(this, browser.getSessionToken()).getTransportControls()
                .playFromSearch(song + " " + performer, extras);
        } catch (RuntimeException error) {
            Toast.makeText(this, R.string.bridge_unavailable, Toast.LENGTH_LONG).show();
        }
    }
    private void update() {
        status.setText(prefs.getString("bridgeStatus", getString(R.string.no_request)));
        try {
            MediaSessionManager manager = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            for (MediaController controller : manager.getActiveSessions(new ComponentName(this, SessionAccess.class))) {
                if (!"com.amazon.mp3".equals(controller.getPackageName())) continue;
                MediaMetadata data = controller.getMetadata();
                String track = data == null ? getString(R.string.no_metadata) :
                    data.getString(MediaMetadata.METADATA_KEY_TITLE) + " — " + data.getString(MediaMetadata.METADATA_KEY_ARTIST);
                android.media.session.PlaybackState playback = controller.getPlaybackState();
                now.setText(getString(R.string.current_track, track,
                    playback == null ? "?" : String.valueOf(playback.getState()))); return;
            }
            now.setText(R.string.no_session);
        } catch (SecurityException error) { now.setText(R.string.need_access); }
    }
    static String normalized(String value) { return MetadataMatcher.key(value); }
    @Override public void onResume() { super.onResume(); handler.post(refresh); }
    @Override public void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    @Override public void onDestroy() { if (browser != null) browser.disconnect(); super.onDestroy(); }
}
