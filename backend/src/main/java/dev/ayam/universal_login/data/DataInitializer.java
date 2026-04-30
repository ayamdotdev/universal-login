package dev.ayam.universal_login.data;

import dev.ayam.universal_login.domain.AuthConfig;
import dev.ayam.universal_login.domain.User;
import dev.ayam.universal_login.domain.UserCredential;
import dev.ayam.universal_login.repository.AuthConfigRepository;
import dev.ayam.universal_login.repository.UserCredentialRepository;
import dev.ayam.universal_login.repository.UserRepository;
import dev.ayam.universal_login.security.CryptoService;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DataInitializer implements CommandLineRunner {
    private static final Logger LOG = LoggerFactory.getLogger(DataInitializer.class);
    private final UserRepository userRepository;
    private final UserCredentialRepository credentialRepository;
    private final AuthConfigRepository authConfigRepository;
    private final CryptoService cryptoService;

    public DataInitializer(UserRepository userRepository,
                           UserCredentialRepository credentialRepository,
                           AuthConfigRepository authConfigRepository,
                           CryptoService cryptoService) {
        this.userRepository = userRepository;
        this.credentialRepository = credentialRepository;
        this.authConfigRepository = authConfigRepository;
        this.cryptoService = cryptoService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        LOG.info("Initializing seed data...");
        seedUser("admin", "admin", "admin@example.com");
        seedUser("auditor", "auditor", "auditor@example.com");
        seedUser("manager", "manager", "manager@example.com");
        seedUser("staff", "staff", "staff@example.com");

        if (authConfigRepository.count() == 0) {
            AuthConfig local = new AuthConfig();
            local.setName("Local Database");
            local.setType("LOCAL");
            local.setEnabled(true);
            local.setConfigJson("{\"description\":\"Default secure local auth\"}");
            local.setCreatedAt(Instant.now());
            local.setUpdatedAt(Instant.now());
            authConfigRepository.save(local);
            LOG.info("Added default LOCAL auth config");
        }

        LOG.info("Seed data initialization complete.");
    }

    private void seedUser(String username, String password, String email) {
        if (userRepository.existsByUsername(username)) return;

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername(username);
        user.setEmail(email);
        user.setCreatedAt(Instant.now());
        userRepository.save(user);

        UserCredential cred = new UserCredential();
        cred.setUserId(user.getId());
        cred.setPasswordHash(cryptoService.hashPassword(password));
        cred.setFailedLoginCount(0);
        credentialRepository.save(cred);
        LOG.info("Added user: {}", username);
    }
}
