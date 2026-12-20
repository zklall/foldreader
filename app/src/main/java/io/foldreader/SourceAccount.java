package io.foldreader;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONArray;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import static java.nio.charset.StandardCharsets.UTF_8;

/** User-entered credentials only. No capture of website inputs or export of session cookies. */
final class SourceAccount {
    private static final String ALIAS = "foldreader-source-v1";
    private final SharedPreferences data;

    SourceAccount(Context context) {
        data = context.getSharedPreferences(ALIAS, Context.MODE_PRIVATE);
    }

    boolean saved() { return data.contains("sealed"); }

    boolean approved(String host) {
        long now = System.currentTimeMillis();
        long granted = data.getLong("allow:" + host, 0);
        return authorized(host, data.getStringSet("sites", java.util.Collections.emptySet()), granted, now);
    }

    static boolean authorized(String host, java.util.Set<String> consent, long granted, long now) {
        if (host.isEmpty()) return false;
        return (SourceLinks.BUILTIN.contains(host) && consent.contains(host))
                || (granted > 0 && granted <= now && now - granted < 14L * 86400000);
    }

    void approve(String host) {
        data.edit().putLong("allow:" + host, System.currentTimeMillis()).apply();
    }

    private static KeyStore store() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        return store;
    }

    void save(String email, String password, String host) throws Exception {
        SecretKey key = (SecretKey) store().getKey(ALIAS, null);
        if (key == null) {
            KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            key = generator.generateKey();
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] encrypted = cipher.doFinal(new JSONArray().put(email).put(password).toString().getBytes(UTF_8));
        data.edit().clear()
                .putStringSet("sites", new java.util.HashSet<>(SourceLinks.BUILTIN))
                .putString("sealed", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString("iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                .putLong("allow:" + host, System.currentTimeMillis()).apply();
    }

    JSONArray read(String host) throws Exception {
        if (!saved() || !approved(host)) throw new SecurityException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, store().getKey(ALIAS, null),
                new GCMParameterSpec(128, Base64.decode(data.getString("iv",""), Base64.NO_WRAP)));
        return new JSONArray(new String(cipher.doFinal(
                Base64.decode(data.getString("sealed",""), Base64.NO_WRAP)), UTF_8));
    }

    void clear() {
        data.edit().clear().apply();
        try { store().deleteEntry(ALIAS); } catch (Exception ignored) { /* Ciphertext was removed. */ }
    }
}
