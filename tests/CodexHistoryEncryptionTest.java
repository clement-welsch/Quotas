package fr.widget.quotas;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

public final class CodexHistoryEncryptionTest {
    private static void rejected(SecretKey key, String scope, byte[] ciphertext) throws Exception {
        try {
            CodexHistoryEncryption.decrypt(key, scope, ciphertext);
            throw new AssertionError("Invalid archive was accepted");
        } catch (GeneralSecurityException expected) { }
    }

    public static void main(String[] args) throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        SecretKey key = generator.generateKey();
        SecretKey otherKey = generator.generateKey();
        String accountA = "a".repeat(64);
        String accountB = "b".repeat(64);
        byte[] reading = "[[123456,60]]".getBytes(StandardCharsets.UTF_8);
        byte[] archive = CodexHistoryEncryption.encrypt(key, accountA, reading);
        if (!Arrays.equals(reading, CodexHistoryEncryption.decrypt(key, accountA, archive))) {
            throw new AssertionError("Verified history was not restored");
        }
        byte[] second = CodexHistoryEncryption.encrypt(key, accountA, reading);
        if (Arrays.equals(Arrays.copyOfRange(archive, 1, 13), Arrays.copyOfRange(second, 1, 13))) {
            throw new AssertionError("History encryption reused a nonce");
        }
        rejected(key, accountB, archive);
        rejected(key, null, archive);
        rejected(otherKey, accountA, archive);
        rejected(key, accountA, Arrays.copyOf(archive, archive.length - 1));
        archive[archive.length - 1] ^= 1;
        rejected(key, accountA, archive);
        try {
            CodexHistoryEncryption.encrypt(key, accountA, new byte[CodexHistoryEncryption.MAX_BYTES + 1]);
            throw new AssertionError("Oversized history was accepted");
        } catch (GeneralSecurityException expected) { }
        System.out.println("Codex local history archive checks passed");
    }
}
