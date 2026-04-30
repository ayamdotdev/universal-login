package dev.ayam.universal_login.security;

import java.nio.ByteBuffer;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
public class TotpService {

    private static final int TIME_STEP_SECONDS = 30;
    private static final int CODE_DIGITS = 6;
    private static final String HMAC_ALGORITHM = "HmacSHA1";

    public boolean verifyCode(byte[] secret, String code) {
        return verifyCode(secret, code, 1);
    }

    public boolean verifyCode(byte[] secret, String code, int allowedWindow) {
        long currentTimeStep = getCurrentTimeStep();
        for (int i = -allowedWindow; i <= allowedWindow; i++) {
            String expected = generateCode(secret, currentTimeStep + i);
            if (constantTimeEquals(expected, code)) {
                return true;
            }
        }
        return false;
    }

    public String generateCode(byte[] secret) {
        return generateCode(secret, getCurrentTimeStep());
    }

    private String generateCode(byte[] secret, long timeStep) {
        byte[] hash = hmacSha1(secret, timeStep);
        int offset = hash[hash.length - 1] & 0xF;
        int binary = ((hash[offset] & 0x7F) << 24)
                | ((hash[offset + 1] & 0xFF) << 16)
                | ((hash[offset + 2] & 0xFF) << 8)
                | (hash[offset + 3] & 0xFF);
        int otp = binary % (int) Math.pow(10, CODE_DIGITS);
        return String.format("%0" + CODE_DIGITS + "d", otp);
    }

    private byte[] hmacSha1(byte[] key, long timeStep) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            byte[] timeBytes = ByteBuffer.allocate(8).putLong(timeStep).array();
            return mac.doFinal(timeBytes);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new RuntimeException("HMAC-SHA1 failed", e);
        }
    }

    private long getCurrentTimeStep() {
        return Instant.now().getEpochSecond() / TIME_STEP_SECONDS;
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a.length() != b.length()) return false;
        int result = 0;
        for (int i = 0; i < a.length(); i++) {
            result |= a.charAt(i) ^ b.charAt(i);
        }
        return result == 0;
    }
}
