package io.github.sinefromabove.musicbridge;

import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.session.MediaControllerCompat;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import java.util.Objects;

/** A guided phone setup. Car requests use incoming metadata, never saved form values. */
public final class MainActivity extends AppCompatActivity {
    private static final String AMAZON = "com.amazon.mp3";
    private SharedPreferences prefs;
    private TextView status, setupTitle, description, trackTitle, trackArtist;
    private MaterialButton primary, skip;
    private View nowCard;
    private SetupState.Step displayedStep;
    private boolean displayedMetadata;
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
        setContentView(R.layout.activity_main);
        View scroll = findViewById(R.id.main_scroll);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        status = findViewById(R.id.connection_status);
        setupTitle = findViewById(R.id.setup_title);
        description = findViewById(R.id.setup_description);
        primary = findViewById(R.id.primary_action);
        skip = findViewById(R.id.skip_action);
        nowCard = findViewById(R.id.now_card);
        trackTitle = findViewById(R.id.track_title);
        trackArtist = findViewById(R.id.track_artist);
        findViewById(R.id.settings_button).setOnClickListener(view -> settings());
        findViewById(R.id.copy_button).setOnClickListener(view -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), getString(R.string.voice_phrase)));
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        });
        skip.setOnClickListener(view -> {
            prefs.edit().putBoolean("metadataChoiceMade", true)
                .putBoolean("correctStructuredMetadata", false).apply();
            update();
        });
        browser = new MediaBrowserCompat(this, new ComponentName(this, BridgeService.class),
            new MediaBrowserCompat.ConnectionCallback() {
                @Override public void onConnected() { sendPendingSearch(); }
            }, null);
        browser.connect();
        acceptSearchIntent(getIntent());
        update();
    }

    private void update() {
        boolean linked = new PersonalKey(this).configured();
        boolean metadata = linked || prefs.getBoolean("onlineMetadata", false);
        MediaController amazon = amazonSession();
        SetupState.Step step = SetupState.next(amazonInstalled(), accessEnabled(), metadata,
            linked || prefs.getBoolean("metadataChoiceMade", false), linked || prefs.contains("correctStructuredMetadata"));
        if (step != displayedStep || metadata != displayedMetadata) {
            boolean changed = displayedStep != null;
            displayedStep = step; displayedMetadata = metadata;
            skip.setVisibility(step == SetupState.Step.METADATA ? View.VISIBLE : View.GONE);
            switch (step) {
                case INSTALL:
                    configure(R.string.status_setup, R.string.install_title, R.string.install_body,
                        R.string.install_action, () -> open(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://play.google.com/store/apps/details?id=" + AMAZON)))); break;
                case ACCESS:
                    configure(R.string.status_setup, R.string.access_title, R.string.access_body,
                        R.string.access_action, this::explainAccess); break;
                case METADATA:
                    configure(R.string.status_ready, R.string.metadata_title, R.string.metadata_body,
                        metadata ? R.string.metadata_upgrade : R.string.metadata_action, () -> explainMetadata(null)); break;
                case READY:
                    configure(R.string.status_ready, R.string.ready_title,
                        metadata ? R.string.ready_body : R.string.ready_limited,
                        R.string.ready_action, this::help); break;
            }
            // Animate only genuine setup transitions, respecting the user's system animation scale.
            if (changed && android.animation.ValueAnimator.areAnimatorsEnabled()) {
                setupTitle.setAlpha(0.5f); setupTitle.animate().alpha(1).setDuration(220).start();
            }
        }
        MediaMetadata song = amazon == null ? null : amazon.getMetadata();
        String title = song == null ? null : song.getString(MediaMetadata.METADATA_KEY_TITLE);
        if (title == null || title.trim().isEmpty()) { nowCard.setVisibility(View.GONE); return; }
        nowCard.setVisibility(View.VISIBLE);
        setTextIfChanged(trackTitle, title);
        String artist = song.getString(MediaMetadata.METADATA_KEY_ARTIST);
        PlaybackState playback = amazon.getPlaybackState();
        int state = playback == null ? PlaybackState.STATE_NONE : playback.getState();
        String stateLabel = getString(state == PlaybackState.STATE_PLAYING ? R.string.now_playing :
            state == PlaybackState.STATE_PAUSED ? R.string.now_paused : R.string.now_other);
        setTextIfChanged(trackArtist, (artist == null || artist.trim().isEmpty() ? "" : artist + " · ") + stateLabel);
    }
    private static void setTextIfChanged(TextView view, String text) {
        if (!Objects.equals(view.getText().toString(), text)) view.setText(text);
    }
    private void configure(int badge, int title, int body, int action, Runnable run) {
        status.setText(badge); setupTitle.setText(title); description.setText(body);
        primary.setText(action); primary.setOnClickListener(view -> run.run());
    }
    private boolean amazonInstalled() {
        try { getPackageManager().getPackageInfo(AMAZON, 0); return true; }
        catch (PackageManager.NameNotFoundException error) { return false; }
    }
    private boolean accessEnabled() {
        return getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(
            new ComponentName(this, SessionAccess.class));
    }
    private MediaController amazonSession() {
        try {
            MediaSessionManager manager = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            MediaController candidate = null;
            for (MediaController controller : manager.getActiveSessions(new ComponentName(this, SessionAccess.class))) {
                if (!AMAZON.equals(controller.getPackageName())) continue;
                if (candidate == null) candidate = controller;
                PlaybackState state = controller.getPlaybackState();
                if (state != null && state.getState() == PlaybackState.STATE_PLAYING) return controller;
            }
            return candidate;
        } catch (SecurityException error) { return null; }
    }
    private void open(Intent intent) {
        try { startActivity(intent); }
        catch (android.content.ActivityNotFoundException | SecurityException error) {
            Toast.makeText(this, R.string.no_activity, Toast.LENGTH_LONG).show();
        }
    }
    private void explainAccess() {
        Sheet sheet = sheet(R.string.access_explanation_title);
        paragraph(sheet.root, getString(R.string.access_explanation));
        paragraph(sheet.root, getString(R.string.access_restricted));
        action(sheet.root, R.string.access_open, true, () -> {
            sheet.dialog.dismiss();
            Intent detail = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    new ComponentName(this, SessionAccess.class).flattenToString());
            if (detail.resolveActivity(getPackageManager()) != null) open(detail);
            else open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        });
        show(sheet);
    }
    private void explainMetadata(MaterialSwitch toggle) {
        Sheet sheet = sheet(R.string.metadata_consent_title);
        paragraph(sheet.root, getString(R.string.metadata_consent));
        action(sheet.root, R.string.metadata_allow, true, () -> {
            prefs.edit().putBoolean("onlineMetadata", true).putBoolean("metadataChoiceMade", true)
                .putBoolean("correctStructuredMetadata", true).apply();
            sheet.dialog.dismiss(); update();
        });
        action(sheet.root, R.string.cancel, false, sheet.dialog::dismiss);
        sheet.dialog.setOnDismissListener(dialog -> {
            if (toggle != null) toggle.setChecked(prefs.getBoolean("onlineMetadata", false));
        });
        show(sheet);
    }
    private void settings() {
        Sheet sheet = sheet(R.string.settings_title);
        paragraph(sheet.root, getString(R.string.settings_caption, BuildConfig.VERSION_NAME));
        MaterialSwitch recognition = new MaterialSwitch(this);
        recognition.setText(R.string.metadata_setting);
        recognition.setTextColor(getColor(R.color.bridge_text));
        recognition.setTextSize(16); recognition.setMinHeight(dp(64));
        recognition.setChecked(prefs.getBoolean("onlineMetadata", false));
        sheet.root.addView(recognition, matchWrap());
        paragraph(sheet.root, getString(R.string.metadata_setting_body));
        MaterialButton upgrade = action(sheet.root, R.string.metadata_upgrade, false, () -> {
            sheet.dialog.dismiss();
            explainMetadata(null);
        });
        upgrade.setVisibility(recognition.isChecked() && !prefs.getBoolean("correctStructuredMetadata", false)
            ? View.VISIBLE : View.GONE);
        recognition.setOnCheckedChangeListener((view, checked) -> {
            if (checked && !prefs.getBoolean("onlineMetadata", false)) explainMetadata(recognition);
            else if (!checked && prefs.getBoolean("onlineMetadata", false)) {
                prefs.edit().putBoolean("onlineMetadata", false).putBoolean("metadataChoiceMade", true)
                    .putBoolean("correctStructuredMetadata", false).apply();
                upgrade.setVisibility(View.GONE);
                update();
            }
        });
        PersonalKey key = new PersonalKey(this);
        action(sheet.root, key.configured() ? R.string.ml_manage : R.string.ml_connect, false, () -> {
            sheet.dialog.dismiss();
            musicLink(key);
        });
        action(sheet.root, R.string.quick_help, false, () -> { sheet.dialog.dismiss(); help(); });
        action(sheet.root, R.string.privacy_project, false, () -> open(new Intent(Intent.ACTION_VIEW,
            Uri.parse("https://github.com/SineFromAbove/music-bridge/blob/main/PRIVACY.md"))));
        action(sheet.root, R.string.support_action, false, () -> { sheet.dialog.dismiss(); support(); });
        action(sheet.root, R.string.close, true, sheet.dialog::dismiss);
        show(sheet);
    }
    private void musicLink(PersonalKey key) {
        Sheet sheet = sheet(R.string.ml_title);
        sheet.dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        paragraph(sheet.root, getString(R.string.ml_consent));
        if (key.configured()) {
            paragraph(sheet.root, getString(R.string.ml_usage, key.requestsThisMonth()));
            if (key.rateLimited()) {
                paragraph(sheet.root, getString(R.string.ml_limited));
                action(sheet.root, R.string.ml_recheck, false, () -> {
                    key.retryAfterUpgrade();
                    sheet.dialog.dismiss();
                    musicLink(key);
                });
            }
            action(sheet.root, R.string.ml_account, false, () -> open(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://musiclink.one/dashboard/usage"))));
        }
        paragraph(sheet.root, getString(R.string.ml_independent));
        if (!BuildConfig.MUSICLINK_PLANS_URL.isEmpty()) {
            action(sheet.root, R.string.ml_plans, false, () -> open(new Intent(Intent.ACTION_VIEW,
                Uri.parse(BuildConfig.MUSICLINK_PLANS_URL))));
        }
        action(sheet.root, R.string.ml_dashboard, false, () -> open(new Intent(Intent.ACTION_VIEW,
            Uri.parse("https://musiclink.one/dashboard"))));
        android.widget.EditText field = new android.widget.EditText(this);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setSaveEnabled(false);
        field.setHint(R.string.ml_key);
        sheet.root.addView(field, matchWrap());
        action(sheet.root, R.string.ml_save, true, () -> {
            try {
                key.save(field.getText().toString().trim());
                sheet.dialog.dismiss();
                Toast.makeText(this, R.string.ml_saved, Toast.LENGTH_SHORT).show();
            } catch (Exception error) { field.setError(getString(R.string.ml_save_error)); }
        });
        if (key.configured()) action(sheet.root, R.string.ml_remove, false, () -> {
            key.remove();
            sheet.dialog.dismiss();
            settings();
        });
        action(sheet.root, R.string.ml_credit, false, () -> open(new Intent(Intent.ACTION_VIEW,
            Uri.parse("https://musiclink.one/"))));
        action(sheet.root, R.string.cancel, false, sheet.dialog::dismiss);
        show(sheet);
    }

    private void help() {
        Sheet sheet = sheet(R.string.quick_help);
        paragraph(sheet.root, getString(R.string.help_body));
        action(sheet.root, R.string.close, true, sheet.dialog::dismiss); show(sheet);
    }
    private void support() {
        Sheet sheet = sheet(R.string.support_title);
        paragraph(sheet.root, getString(R.string.support_body));
        paragraph(sheet.root, prefs.getString("bridgeStatus", getString(R.string.no_request)));
        action(sheet.root, R.string.share_report, true, () -> {
            Sheet confirm = sheet(R.string.share_report);
            paragraph(confirm.root, getString(R.string.report_warning));
            action(confirm.root, R.string.share_report, true, () -> {
                confirm.dialog.dismiss();
                String report = "Music Bridge " + BuildConfig.VERSION_NAME + "\n" + prefs.getString("log", "");
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, report), getString(R.string.share_report)));
            });
            action(confirm.root, R.string.cancel, false, confirm.dialog::dismiss); show(confirm);
        });
        action(sheet.root, R.string.clear_report, false, () -> {
            SharedPreferences.Editor cleanup = prefs.edit().clear();
            for (String key : new String[]{"onlineMetadata", "metadataChoiceMade", "correctStructuredMetadata"}) {
                if (prefs.contains(key)) cleanup.putBoolean(key, prefs.getBoolean(key, false));
            }
            cleanup.apply();
            Toast.makeText(this, R.string.cleared, Toast.LENGTH_SHORT).show(); sheet.dialog.dismiss(); update();
        });
        action(sheet.root, R.string.close, false, sheet.dialog::dismiss); show(sheet);
    }
    private static final class Sheet {
        final BottomSheetDialog dialog;
        final LinearLayout root;
        Sheet(BottomSheetDialog dialog, LinearLayout root) { this.dialog = dialog; this.root = root; }
    }
    private Sheet sheet(int title) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(28), dp(24), dp(28), dp(36));
        scroll.addView(root); dialog.setContentView(scroll);
        TextView heading = new TextView(this);
        heading.setTextAppearance(R.style.Bridge_Headline); heading.setText(title);
        root.addView(heading, matchWrap());
        return new Sheet(dialog, root);
    }
    private void show(Sheet sheet) {
        sheet.dialog.show();
        sheet.dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        sheet.dialog.getBehavior().setMaxHeight((int) (getResources().getDisplayMetrics().heightPixels * 0.92f));
    }
    private void paragraph(LinearLayout root, String text) {
        TextView view = new TextView(this); view.setTextAppearance(R.style.Bridge_Body);
        view.setText(text); view.setPadding(0, dp(16), 0, dp(8));
        root.addView(view, matchWrap());
    }
    private MaterialButton action(LinearLayout root, int text, boolean filled, Runnable run) {
        MaterialButton button = new MaterialButton(this, null, filled ?
            com.google.android.material.R.attr.materialButtonStyle : androidx.appcompat.R.attr.borderlessButtonStyle);
        button.setText(text); button.setAllCaps(false); button.setMinHeight(dp(filled ? 60 : 48));
        button.setGravity(Gravity.CENTER); button.setOnClickListener(view -> run.run());
        LinearLayout.LayoutParams params = matchWrap(); params.topMargin = dp(8);
        root.addView(button, params);
        return button;
    }
    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent); acceptSearchIntent(intent);
    }
    private void acceptSearchIntent(Intent intent) {
        if (intent == null || !MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH.equals(intent.getAction())) return;
        String query = intent.getStringExtra(android.app.SearchManager.QUERY);
        String title = intent.getStringExtra(MediaStore.EXTRA_MEDIA_TITLE);
        if ((query == null || query.trim().isEmpty()) && (title == null || title.trim().isEmpty())) return;
        pendingQuery = query;
        pendingExtras = new Bundle();
        for (String key : new String[]{MediaStore.EXTRA_MEDIA_TITLE, MediaStore.EXTRA_MEDIA_ARTIST, MediaStore.EXTRA_MEDIA_ALBUM}) {
            String value = intent.getStringExtra(key);
            if (value != null) pendingExtras.putString(key, value);
        }
        intent.setAction(null); sendPendingSearch();
    }
    private void sendPendingSearch() {
        if (pendingExtras == null || browser == null || !browser.isConnected()) return;
        Bundle extras = pendingExtras; String query = pendingQuery;
        pendingExtras = null; pendingQuery = null;
        new MediaControllerCompat(this, browser.getSessionToken()).getTransportControls().playFromSearch(query, extras);
    }
    static String normalized(String value) { return MetadataMatcher.key(value); }
    @Override public void onResume() { super.onResume(); handler.post(refresh); }
    @Override public void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    @Override public void onDestroy() { if (browser != null) browser.disconnect(); super.onDestroy(); }
}
