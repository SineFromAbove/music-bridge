package io.github.sinefromabove.musicbridge;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class PersonalKey {
    private static final String ALIAS = "musiclink-personal";
    final SharedPreferences preferences;

    PersonalKey(Context context) {
        preferences = context.getSharedPreferences(ALIAS, Context.MODE_PRIVATE);
    }

    boolean configured() { return preferences.contains("value"); }
    void remove() { synchronized (PersonalKey.class) { preferences.edit().clear().apply(); } }

    String savedValue() { return preferences.getString("value", ""); }

    private static String month() {
        return java.time.YearMonth.now(java.time.ZoneOffset.UTC).toString();
    }

    long requestsThisMonth() {
        return month().equals(preferences.getString("period", "")) ? preferences.getLong("count", 0) : 0;
    }

    void countRequest(String snapshot) {
        synchronized (PersonalKey.class) {
            if (!snapshot.equals(savedValue())) return;
            String period = month();
            long previous = period.equals(preferences.getString("period", "")) ? preferences.getLong("count", 0) : 0;
            preferences.edit().putString("period", period).putLong("count", previous + 1).apply();
        }
    }

    boolean rateLimited() { return preferences.getLong("retryAt", 0) > System.currentTimeMillis(); }

    void recordLimit(String snapshot, String retryAfter) {
        synchronized (PersonalKey.class) {
            if (snapshot.equals(savedValue())) preferences.edit().putLong("retryAt",
                retryTime(java.time.Instant.now(), retryAfter)).apply();
        }
    }

    static long retryTime(java.time.Instant now, String retryAfter) {
        long next = java.time.YearMonth.from(now.atZone(java.time.ZoneOffset.UTC)).plusMonths(1)
            .atDay(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
        if (retryAfter != null) {
            long seconds;
            try { seconds = Long.parseLong(retryAfter.trim()); }
            catch (NumberFormatException invalid) { seconds = 60; }
            next = now.toEpochMilli() + 1000 * Math.max(1, Math.min(86400, seconds));
        }
        return next;
    }

    void retryAfterUpgrade() { preferences.edit().remove("retryAt").apply(); }

    private SecretKey secret(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(ALIAS, null);
        if (existing != null || !create) return existing;
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    void save(String value) throws Exception {
        if (!value.matches("[!-~]{1,2048}")) throw new IllegalArgumentException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secret(true));
        String iv = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP);
        String data = Base64.encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        synchronized (PersonalKey.class) {
            if (configured()) {
                try { if (value.equals(read())) return; }
                catch (Exception unreadable) { /* Replace an unreadable saved key. */ }
            }
            preferences.edit().clear().putString("value", iv + "." + data).apply();
        }
    }

    String read() throws Exception {
        return read(savedValue());
    }

    String read(String snapshot) throws Exception {
        String[] parts = snapshot.split("\\.");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, secret(false), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }
}
