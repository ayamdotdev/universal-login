package dev.ayam.universal_login.security;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class CryptoService {

    private static final int ARGON2_MEMORY_KB = 65536;
    private static final int ARGON2_ITERATIONS = 3;
    private static final int ARGON2_PARALLELISM = 4;
    private static final int ARGON2_HASH_LENGTH = 32;
    private static final int SALT_LENGTH = 16;
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_LENGTH = 128;

    private final SecureRandom random = new SecureRandom();
    private final String pepper;
    private final SecretKeySpec mfaMasterKey;

    public CryptoService(
            @Value("${auth.pepper:}") String pepperBase64,
            @Value("${auth.mfa-master-key:}") String mfaMasterKeyBase64) {
        this.pepper = decodeOrGenerate(pepperBase64, 32);
        this.mfaMasterKey = new SecretKeySpec(
                Base64.getDecoder().decode(decodeOrGenerate(mfaMasterKeyBase64, 32)), "AES");
    }

    public String hashPassword(String password) {
        byte[] salt = new byte[SALT_LENGTH];
        random.nextBytes(salt);

        byte[] peppered = concatenate(password.getBytes(StandardCharsets.UTF_8),
                Base64.getDecoder().decode(pepper));

        Argon2Parameters params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withSalt(salt)
                .withIterations(ARGON2_ITERATIONS)
                .withMemoryAsKB(ARGON2_MEMORY_KB)
                .withParallelism(ARGON2_PARALLELISM)
                .build();

        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(params);
        byte[] hash = new byte[ARGON2_HASH_LENGTH];
        generator.generateBytes(peppered, hash);

        return "$argon2id$v=19$m=" + ARGON2_MEMORY_KB +
                ",t=" + ARGON2_ITERATIONS +
                ",p=" + ARGON2_PARALLELISM +
                "$" + Base64.getEncoder().withoutPadding().encodeToString(salt) +
                "$" + Base64.getEncoder().withoutPadding().encodeToString(hash);
    }

    public boolean verifyPassword(String password, String storedHash) {
        String[] parts = storedHash.split("\\$");
        if (parts.length < 6) return false;

        int memory = Integer.parseInt(parts[3].split(",")[0].substring(2));
        int iterations = Integer.parseInt(parts[3].split(",")[1].substring(2));
        int parallelism = Integer.parseInt(parts[3].split(",")[2].substring(2));
        byte[] salt = Base64.getDecoder().decode(parts[4]);

        byte[] peppered = concatenate(password.getBytes(StandardCharsets.UTF_8),
                Base64.getDecoder().decode(pepper));

        Argon2Parameters params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withSalt(salt)
                .withIterations(iterations)
                .withMemoryAsKB(memory)
                .withParallelism(parallelism)
                .build();

        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(params);
        byte[] hash = new byte[ARGON2_HASH_LENGTH];
        generator.generateBytes(peppered, hash);

        byte[] storedHashBytes = Base64.getDecoder().decode(parts[5]);
        return constantTimeEquals(hash, storedHashBytes);
    }

    public String encryptAesGcm(String plaintext) {
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            random.nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, mfaMasterKey, new GCMParameterSpec(GCM_TAG_LENGTH, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            byte[] combined = concatenate(iv, ciphertext);
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new RuntimeException("Encryption failed", e);
        }
    }

    public String decryptAesGcm(String encrypted) {
        try {
            byte[] combined = Base64.getDecoder().decode(encrypted);
            byte[] iv = new byte[GCM_IV_LENGTH];
            byte[] ciphertext = new byte[combined.length - GCM_IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH);
            System.arraycopy(combined, GCM_IV_LENGTH, ciphertext, 0, ciphertext.length);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, mfaMasterKey, new GCMParameterSpec(GCM_TAG_LENGTH, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("Decryption failed", e);
        }
    }

    public byte[] generateRandomBytes(int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }

    private boolean constantTimeEquals(byte[] a, byte[] b) {
        if (a.length != b.length) return false;
        int result = 0;
        for (int i = 0; i < a.length; i++) {
            result |= a[i] ^ b[i];
        }
        return result == 0;
    }

    private byte[] concatenate(byte[] a, byte[] b) {
        byte[] result = new byte[a.length + b.length];
        System.arraycopy(a, 0, result, 0, a.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }

    private String decodeOrGenerate(String base64, int byteLength) {
        if (base64 != null && !base64.isBlank()) {
            return base64;
        }
        byte[] bytes = new byte[byteLength];
        random.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
