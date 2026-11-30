package io.github.sinefromabove.musicbridge;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import java.io.File;
import java.io.FileOutputStream;

/** Real Android inflation, consent-cancellation and layout captures. Never grants system access or plays music. */
public final class UiDeviceChecks extends Instrumentation {
    private Activity activity;
    private boolean originalOnline, originalStructured, originalStructuredChoice;
    private final StringBuilder report = new StringBuilder();
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        int result = Activity.RESULT_OK;
        try {
            activity = startActivitySync(new Intent(getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            SharedPreferences prefs = activity.getSharedPreferences("probe", 0);
            originalOnline = prefs.getBoolean("onlineMetadata", false);
            originalStructured = prefs.getBoolean("correctStructuredMetadata", false);
            originalStructuredChoice = prefs.contains("correctStructuredMetadata");
            waitForIdleSync();
            runOnMainSync(() -> {
                checkLocales();
                View root = activity.getWindow().getDecorView();
                check(activity.findViewById(R.id.primary_action) instanceof MaterialButton, "Material primary action missing");
                check(count(root, EditText.class) == 0, "Developer search fields leaked into home");
                ScrollView scroll = activity.findViewById(R.id.main_scroll);
                capture(scroll.getChildAt(0), "home.png");
                Drawable icon = activity.getPackageManager().getApplicationIcon(activity.getApplicationInfo());
                Bitmap bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
                icon.setBounds(0, 0, 512, 512); icon.draw(new Canvas(bitmap)); save(bitmap, "icon.png");
                Bitmap round = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
                Canvas roundCanvas = new Canvas(round);
                android.graphics.Path mask = new android.graphics.Path();
                mask.addCircle(256, 256, 256, android.graphics.Path.Direction.CW);
                roundCanvas.clipPath(mask); icon.draw(roundCanvas); save(round, "icon-round.png");
                Drawable mono = activity.getDrawable(R.drawable.ic_launcher_monochrome).mutate();
                mono.setTint(0xFF123C3D);
                Drawable themed = new android.graphics.drawable.AdaptiveIconDrawable(
                    new android.graphics.drawable.ColorDrawable(0xFFB9E5E4), mono);
                Bitmap themedBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
                themed.setBounds(0, 0, 512, 512); themed.draw(new Canvas(themedBitmap)); save(themedBitmap, "icon-themed.png");
                activity.findViewById(R.id.settings_button).performClick();
            });
            waitForIdleSync();
            runOnMainSync(() -> {
                View window = windowWith(activity.getString(R.string.settings_title));
                check(window != null, "Settings sheet failed to open");
                check(count(window, MaterialSwitch.class) == 1, "Settings must contain exactly one switch");
                capture(sheetView(window), "settings.png");
                if (!originalOnline) {
                    MaterialSwitch toggle = (MaterialSwitch) first(window, MaterialSwitch.class);
                    toggle.performClick();
                } else if (!originalStructured) {
                    View upgrade = text(window, activity.getString(R.string.metadata_upgrade));
                    check(upgrade != null && upgrade.isShown(), "Cannot opt in to expanded recognition");
                    upgrade.performClick();
                }
            });
            waitForIdleSync();
            runOnMainSync(() -> {
                if (!originalOnline || !originalStructured) {
                    View consent = windowWith(activity.getString(R.string.metadata_consent_title));
                    check(consent != null, "Enabling recognition bypassed the disclosure");
                    capture(sheetView(consent), "consent.png");
                    View cancel = text(consent, activity.getString(R.string.cancel));
                    check(cancel != null, "Consent cancellation unavailable"); cancel.performClick();
                }
            });
            waitForIdleSync();
            if (originalOnline && !originalStructured) {
                runOnMainSync(() -> activity.findViewById(R.id.settings_button).performClick());
                waitForIdleSync();
            }
            runOnMainSync(() -> {
                View settings = windowWith(activity.getString(R.string.settings_title));
                MaterialSwitch toggle = (MaterialSwitch) first(settings, MaterialSwitch.class);
                check(toggle.isChecked() == originalOnline && prefs.getBoolean("onlineMetadata", false) == originalOnline,
                    "Cancelling consent changed existing lookup permission");
                check(prefs.getBoolean("correctStructuredMetadata", false) == originalStructured
                    && prefs.contains("correctStructuredMetadata") == originalStructuredChoice,
                    "Cancelling consent changed the scope of lookup");
                report.append("PASS: Material UI inflated; no manual search fields; one setting; switch matches stored choice.\n");
                report.append(originalOnline && originalStructured ? "Existing expanded opt-in preserved.\n"
                    : "Disclosure and consent cancellation verified.\n");
                activity.finish();
            });
        } catch (Exception | AssertionError error) { result = Activity.RESULT_CANCELED; report.append("FAIL: ").append(error); }
        Bundle output = new Bundle(); output.putString("stream", report.toString()); finish(result, output);
    }

    private void checkLocales() {
        for (String language : "en it fr de es pt nl pl ro cs sk hu el bg hr sl sv da nb fi et lv lt uk ru tr ca".split(" ")) {
            android.content.res.Configuration config = new android.content.res.Configuration(activity.getResources().getConfiguration());
            config.setLocales(new android.os.LocaleList(java.util.Locale.forLanguageTag(language)));
            android.content.Context localized = activity.createConfigurationContext(config);
            android.view.ContextThemeWrapper themed = new android.view.ContextThemeWrapper(localized, R.style.Theme_MusicBridge);
            View layout = android.view.LayoutInflater.from(themed).inflate(R.layout.activity_main, null, false);
            check(layout.findViewById(R.id.primary_action) instanceof MaterialButton, language + ": Material layout inflation failed");
            for (int key : new int[]{R.string.metadata_consent, R.string.access_explanation, R.string.report_warning,
                R.string.help_body, R.string.error_request, R.string.error_amazon, R.string.metadata_upgrade}) {
                String translated = localized.getString(key);
                check(!translated.trim().isEmpty(), language + ": empty translation");
                if (!language.equals("en")) {
                    android.content.res.Configuration english = new android.content.res.Configuration(config);
                    english.setLocales(new android.os.LocaleList(java.util.Locale.ENGLISH));
                    check(!translated.equals(activity.createConfigurationContext(english).getString(key)), language + ": English fallback");
                }
            }
            // Draw a long-word and a non-Latin example without changing the phone's language.
            if (language.equals("de") || language.equals("uk")) {
                int width = Math.round(360 * localized.getResources().getDisplayMetrics().density);
                layout.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                layout.layout(0, 0, layout.getMeasuredWidth(), layout.getMeasuredHeight());
                capture(layout, "locale-" + language + ".png");
            }
        }
        report.append("PASS: 27 locales resolved privacy/help/error resources and inflated Material layouts.\n");
    }
    private View sheetView(View window) {
        View sheet = window.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        return sheet == null ? window : sheet;
    }
    private View windowWith(String value) {
        for (View root : WindowInspector.getGlobalWindowViews()) if (text(root, value) != null) return root;
        return null;
    }
    private View text(View root, String value) {
        if (root instanceof TextView && value.contentEquals(((TextView) root).getText())) return root;
        if (root instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) {
            View found = text(((ViewGroup) root).getChildAt(i), value); if (found != null) return found;
        }
        return null;
    }
    private View first(View root, Class<?> type) {
        if (root == null) return null;
        if (type.isInstance(root)) return root;
        if (root instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) {
            View found = first(((ViewGroup) root).getChildAt(i), type); if (found != null) return found;
        }
        return null;
    }
    private int count(View root, Class<?> type) {
        int count = type.isInstance(root) ? 1 : 0;
        if (root instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++)
            count += count(((ViewGroup) root).getChildAt(i), type);
        return count;
    }
    private void capture(View view, String name) {
        check(view.getWidth() > 0 && view.getHeight() > 0, "Layout not measured for " + name);
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap); canvas.drawColor(0xFF090E13); view.draw(canvas); save(bitmap, name);
    }
    private void save(Bitmap bitmap, String name) {
        File destination = new File(getTargetContext().getExternalFilesDir(null), name);
        try (FileOutputStream output = new FileOutputStream(destination)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
            report.append("Capture: ").append(name).append('\n');
        } catch (Exception error) { throw new AssertionError(error); }
        finally { bitmap.recycle(); }
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
