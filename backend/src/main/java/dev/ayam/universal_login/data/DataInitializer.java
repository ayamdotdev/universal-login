package dev.ayam.universal_login.data;

import dev.ayam.universal_login.domain.AuthConfig;
import dev.ayam.universal_login.repository.AuthConfigRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {
    private static final Logger LOG = LoggerFactory.getLogger(DataInitializer.class);
    private final AuthConfigRepository authConfigRepository;

    public DataInitializer(AuthConfigRepository authConfigRepository) {
        this.authConfigRepository = authConfigRepository;
    }

    @Override
    public void run(String... args) {
        LOG.info("Checking initialization state...");
        if (authConfigRepository.count() == 0) {
            LOG.info("No auth configs found. Setup wizard will be shown on first visit.");
        } else {
            LOG.info("Found {} auth config(s). Setup complete.", authConfigRepository.count());
        }
    }
}
