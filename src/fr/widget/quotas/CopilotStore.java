package fr.widget.quotas;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.YearMonth;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class CopilotStore {
    private static final String ALIAS = "quotas_copilot_account_v1";
    private static final String CIPHER = "AES/GCM/NoPadding";
    static final String ACCOUNT = "account";
    private static final String LAST_TIME = "read_at";
    private static final String MONTH = "month";
    private static final String AMOUNT = "gross";
    private static final String ERROR = "error";

    private CopilotStore() {}

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("copilot_personal", Context.MODE_PRIVATE);
    }

    static String account(Context context) {
        return prefs(context).getString(ACCOUNT, null);
    }

    private static KeyStore keyStore() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        return ks;
    }

    private static SecretKey key(boolean create) throws Exception {
        KeyStore ks = keyStore();
        SecretKey existing = (SecretKey) ks.getKey(ALIAS, null);
        if (existing != null || !create) return existing;
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return kg.generateKey();
    }

    static synchronized void connect(Context context, String login, String token) throws Exception {
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] ciphertext = cipher.doFinal((login + "\n" + token).getBytes(StandardCharsets.UTF_8));
        String record = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + "."
                + Base64.encodeToString(ciphertext, Base64.NO_WRAP);
        if (!prefs(context).edit().clear().putString(ACCOUNT, record).commit()) {
            throw new IllegalStateException("Cannot save account");
        }
    }

    static synchronized void disconnect(Context context) {
        prefs(context).edit().clear().apply();
        try {
            keyStore().deleteEntry(ALIAS);
        } catch (Exception ignored) {
            // The account record is already deleted.
        }
    }

    static synchronized String[] credentials(String record) throws Exception {
        String[] parts = record.split("\\.", 2);
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.DECRYPT_MODE, key(false),
                new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)),
                StandardCharsets.UTF_8).split("\n", 2);
    }

    static synchronized void complete(Context context, String record, YearMonth month, Double quantity, int error) {
        if (!record.equals(account(context))) return;
        SharedPreferences.Editor editor = prefs(context).edit().putInt(ERROR, error);
        if (error == 0) {
            editor.putString(MONTH, month.toString()).putLong(LAST_TIME, System.currentTimeMillis());
            if (quantity == null) editor.remove(AMOUNT);
            else editor.putLong(AMOUNT, Double.doubleToRawLongBits(quantity));
        }
        editor.apply();
    }

    static Reading reading(Context context) {
        // A single preferences snapshot keeps the fields consistent without putting
        // the UI behind the monitor held during Android Keystore operations.
        Map<String, ?> snapshot = prefs(context).getAll();
        boolean configured = snapshot.get(ACCOUNT) instanceof String;
        int error = snapshot.get(ERROR) instanceof Integer ? (Integer) snapshot.get(ERROR) : 0;
        if (!configured || !CopilotUsage.currentMonth().toString().equals(snapshot.get(MONTH))) {
            return new Reading(configured, null, 0, error);
        }
        long observed = snapshot.get(LAST_TIME) instanceof Long ? (Long) snapshot.get(LAST_TIME) : 0;
        Object amount = snapshot.get(AMOUNT);
        Double quantity = amount instanceof Long ? Double.longBitsToDouble((Long) amount) : null;
        return new Reading(true, quantity, observed, error);
    }

    static final class Reading {
        final boolean configured;
        final Double quantity;
        final long observed;
        final int error;

        Reading(boolean configured, Double quantity, long observed, int error) {
            this.configured = configured;
            this.quantity = quantity;
            this.observed = observed;
            this.error = error;
        }
    }
}
