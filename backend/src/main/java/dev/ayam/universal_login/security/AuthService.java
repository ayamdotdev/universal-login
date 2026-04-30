package dev.ayam.universal_login.security;

import dev.ayam.universal_login.domain.User;
import dev.ayam.universal_login.domain.UserCredential;
import dev.ayam.universal_login.repository.UserCredentialRepository;
import dev.ayam.universal_login.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCKOUT_MINUTES = 15;

    private final UserRepository userRepository;
    private final UserCredentialRepository credentialRepository;
    private final CryptoService cryptoService;
    private final TotpService totpService;
    private final JwtService jwtService;
    private final Map<String, PendingMfa> pendingMfaSessions = new ConcurrentHashMap<>();

    public AuthService(UserRepository userRepository,
                       UserCredentialRepository credentialRepository,
                       CryptoService cryptoService,
                       TotpService totpService,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.credentialRepository = credentialRepository;
        this.cryptoService = cryptoService;
        this.totpService = totpService;
        this.jwtService = jwtService;
    }

    @Transactional
    public User register(String username, String password, String email) {
        if (userRepository.existsByUsername(username)) {
            throw new AuthException("Registration failed");
        }
        if (email != null && !email.isBlank() && userRepository.existsByEmail(email)) {
            throw new AuthException("Registration failed");
        }

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername(username);
        user.setEmail(email);
        user.setCreatedAt(Instant.now());
        userRepository.save(user);

        String hash = cryptoService.hashPassword(password);
        UserCredential cred = new UserCredential();
        cred.setUserId(user.getId());
        cred.setPasswordHash(hash);
        cred.setFailedLoginCount(0);
        credentialRepository.save(cred);

        return user;
    }

    public LoginResult login(String username, String password) {
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return LoginResult.failure("Invalid username or password");
        }

        UserCredential cred = credentialRepository.findById(user.getId()).orElse(null);
        if (cred == null) {
            return LoginResult.failure("Invalid username or password");
        }
        cred.markNew(false);

        if (cred.getLockoutUntil() != null && cred.getLockoutUntil().isAfter(Instant.now())) {
            return LoginResult.failure("Account locked. Try again later.");
        }

        if (!cryptoService.verifyPassword(password, cred.getPasswordHash())) {
            handleFailedLogin(cred);
            return LoginResult.failure("Invalid username or password");
        }

        cred.setFailedLoginCount(0);
        cred.setLockoutUntil(null);
        credentialRepository.save(cred);

        if (cred.isMfaEnabled()) {
            String sessionId = UUID.randomUUID().toString();
            pendingMfaSessions.put(sessionId, new PendingMfa(user.getId(), Instant.now().plus(5, ChronoUnit.MINUTES)));
            return LoginResult.mfaRequired(sessionId);
        }

        String token = jwtService.generateToken(user.getUsername(), java.util.List.of("ROLE_USER"), "local");
        return LoginResult.success(token);
    }

    public LoginResult verifyMfa(String mfaSessionId, String code) {
        PendingMfa pending = pendingMfaSessions.remove(mfaSessionId);
        if (pending == null || pending.expiresAt.isBefore(Instant.now())) {
            return LoginResult.failure("MFA session expired or invalid");
        }

        UserCredential cred = credentialRepository.findById(pending.userId).orElse(null);
        if (cred == null || !cred.isMfaEnabled()) {
            return LoginResult.failure("MFA not configured");
        }
        cred.markNew(false);

        String decryptedSecret = cryptoService.decryptAesGcm(cred.getMfaSecretEnc());
        byte[] secretBytes = Base64.getDecoder().decode(decryptedSecret);

        if (!totpService.verifyCode(secretBytes, code)) {
            pendingMfaSessions.put(mfaSessionId, pending);
            return LoginResult.failure("Invalid MFA code");
        }

        User user = userRepository.findById(pending.userId).orElse(null);
        if (user == null) {
            return LoginResult.failure("User not found");
        }

        String token = jwtService.generateToken(user.getUsername(), java.util.List.of("ROLE_USER"), "local");
        return LoginResult.success(token);
    }

    @Transactional
    public MfaSetupResult setupMfa(UUID userId) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            throw new AuthException("User not found");
        }

        byte[] secretBytes = cryptoService.generateRandomBytes(20);
        String secretBase32 = base32Encode(secretBytes);
        String encrypted = cryptoService.encryptAesGcm(Base64.getEncoder().encodeToString(secretBytes));

        UserCredential cred = credentialRepository.findById(userId).orElse(null);
        if (cred == null) {
            throw new AuthException("Credentials not found");
        }
        cred.markNew(false);
        cred.setMfaSecretEnc(encrypted);
        credentialRepository.save(cred);

        String otpAuthUrl = "otpauth://totp/UniversalLogin:" + user.getUsername()
                + "?secret=" + secretBase32
                + "&issuer=UniversalLogin";

        return new MfaSetupResult(secretBase32, otpAuthUrl);
    }

    public boolean verifyMfaSetup(UUID userId, String code) {
        UserCredential cred = credentialRepository.findById(userId).orElse(null);
        if (cred == null || !cred.isMfaEnabled()) {
            return false;
        }

        String decryptedSecret = cryptoService.decryptAesGcm(cred.getMfaSecretEnc());
        byte[] secretBytes = Base64.getDecoder().decode(decryptedSecret);
        return totpService.verifyCode(secretBytes, code);
    }

    private void handleFailedLogin(UserCredential cred) {
        int newCount = cred.getFailedLoginCount() + 1;
        cred.setFailedLoginCount(newCount);
        if (newCount >= MAX_FAILED_ATTEMPTS) {
            cred.setLockoutUntil(Instant.now().plus(LOCKOUT_MINUTES, ChronoUnit.MINUTES));
        }
        credentialRepository.save(cred);
    }

    public User findByUsername(String username) {
        return userRepository.findByUsername(username).orElse(null);
    }

    public record LoginResult(boolean success, String accessToken, String error, boolean mfaRequired, String mfaSessionId) {
        static LoginResult success(String token) { return new LoginResult(true, token, null, false, null); }
        static LoginResult failure(String error) { return new LoginResult(false, null, error, false, null); }
        static LoginResult mfaRequired(String sessionId) { return new LoginResult(false, null, null, true, sessionId); }
    }

    public record MfaSetupResult(String secret, String otpAuthUrl) {}

    private record PendingMfa(UUID userId, Instant expiresAt) {}

    public static class AuthException extends RuntimeException {
        public AuthException(String message) { super(message); }
    }

    private String base32Encode(byte[] data) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        StringBuilder result = new StringBuilder();
        int buffer = 0, bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                bitsLeft -= 5;
                result.append(alphabet.charAt((buffer >> bitsLeft) & 0x1F));
            }
        }
        if (bitsLeft > 0) {
            result.append(alphabet.charAt((buffer << (5 - bitsLeft)) & 0x1F));
        }
        return result.toString();
    }
}
