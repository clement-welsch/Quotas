package fr.widget.quotas;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** Account-worker only. The caller supplies only an already verified opaque scope. */
final class CodexHistoryArchive {
    private static final String ALIAS_PREFIX = "quotas.history.v1.";
    private static final int MAX_ARCHIVES = 16;

    private CodexHistoryArchive() {}

    static boolean validScope(String scope) {
        return scope != null && scope.matches("[0-9a-f]{64}");
    }

    private static File directory(Context context) {
        return new File(context.getNoBackupFilesDir(), "codex-history-v1");
    }

    private static AtomicFile file(Context context, String scope) {
        if (!validScope(scope)) throw new IllegalArgumentException("Unverified history scope");
        return new AtomicFile(new File(directory(context), scope + ".archive"));
    }

    private static KeyStore keys() throws Exception {
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        return keys;
    }

    private static SecretKey key(String scope, boolean create) throws Exception {
        String alias = ALIAS_PREFIX + scope;
        java.security.Key existing = keys().getKey(alias, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        if (!create || existing != null) throw new IOException("History key unavailable");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }

    static String read(Context context, String scope) throws Exception {
        AtomicFile archive = file(context, scope);
        try (FileInputStream input = archive.openRead()) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int count; (count = input.read(buffer)) != -1;) {
                if (bytes.size() + count > CodexHistoryEncryption.MAX_BYTES + 32) {
                    throw new IOException("History archive exceeds limit");
                }
                bytes.write(buffer, 0, count);
            }
            return new String(CodexHistoryEncryption.decrypt(key(scope, false), scope, bytes.toByteArray()),
                    StandardCharsets.UTF_8);
        } catch (FileNotFoundException missing) {
            if (present(archive.getBaseFile())) throw missing;
            return "[]";
        }
    }

    static void write(Context context, String scope, String json) throws Exception {
        AtomicFile archive = file(context, scope);
        File directory = directory(context);
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("History directory unavailable");
        if (!archive.getBaseFile().exists()) {
            String[] files = directory.list((parent, name) -> name.endsWith(".archive"));
            if (files == null || files.length >= MAX_ARCHIVES) throw new IOException("History archive limit reached");
        }
        byte[] ciphertext = CodexHistoryEncryption.encrypt(key(scope, true), scope,
                json.getBytes(StandardCharsets.UTF_8));
        FileOutputStream output = archive.startWrite();
        try {
            output.write(ciphertext);
            output.getFD().sync();
            archive.finishWrite(output);
        } catch (IOException | RuntimeException failure) {
            archive.failWrite(output);
            throw failure;
        }
    }

    static void erase(Context context, String scope) throws Exception {
        AtomicFile archive = file(context, scope);
        KeyStore keys = keys();
        String alias = ALIAS_PREFIX + scope;
        if (keys.containsAlias(alias)) keys.deleteEntry(alias);
        archive.delete();
        if (present(archive.getBaseFile())) throw new IOException("History archive not deleted");
    }

    private static boolean present(File base) {
        return base.exists() || new File(base.getPath() + ".bak").exists()
                || new File(base.getPath() + ".new").exists();
    }
}
