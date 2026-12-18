package fr.widget.quotas;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class CodexHistoryEncryption {
    static final int MAX_BYTES = 256 * 1024;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BYTES = 16;
    private static final byte VERSION = 1;

    private CodexHistoryEncryption() {}

    static byte[] encrypt(SecretKey key, String scope, byte[] plaintext) throws GeneralSecurityException {
        if (plaintext.length > MAX_BYTES) throw new GeneralSecurityException("History payload exceeds limit");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        cipher.updateAAD(aad(scope));
        byte[] nonce = cipher.getIV();
        if (nonce.length != NONCE_BYTES) throw new GeneralSecurityException("Unexpected history nonce");
        byte[] encrypted = cipher.doFinal(plaintext);
        byte[] archive = new byte[1 + NONCE_BYTES + encrypted.length];
        archive[0] = VERSION;
        System.arraycopy(nonce, 0, archive, 1, NONCE_BYTES);
        System.arraycopy(encrypted, 0, archive, 1 + NONCE_BYTES, encrypted.length);
        return archive;
    }

    static byte[] decrypt(SecretKey key, String scope, byte[] archive) throws GeneralSecurityException {
        int header = 1 + NONCE_BYTES;
        if (archive.length < header + TAG_BYTES || archive.length > header + TAG_BYTES + MAX_BYTES
                || archive[0] != VERSION) throw new GeneralSecurityException("Invalid history archive");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key,
                new GCMParameterSpec(TAG_BYTES * 8, Arrays.copyOfRange(archive, 1, header)));
        cipher.updateAAD(aad(scope));
        return cipher.doFinal(archive, header, archive.length - header);
    }

    private static byte[] aad(String scope) throws GeneralSecurityException {
        if (scope == null || !scope.matches("[0-9a-f]{64}")) {
            throw new GeneralSecurityException("Unverified history scope");
        }
        return ("Quotas/Codex/history/v1/" + scope).getBytes(StandardCharsets.US_ASCII);
    }
}
