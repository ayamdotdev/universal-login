package backend.data;

import backend.domain.User;
import backend.repository.UserRepository;
import io.micronaut.context.event.StartupEvent;
import io.micronaut.runtime.event.annotation.EventListener;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public class DataInitializer {
    private static final Logger LOG = LoggerFactory.getLogger(DataInitializer.class);
    private final UserRepository userRepository;

    public DataInitializer(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @EventListener
    public void onStartup(StartupEvent event) {
        LOG.info("Initializing dummy data if missing...");
        addIfMissing("admin", "admin", "local");
        addIfMissing("auditor", "auditor", "local");
        addIfMissing("manager", "manager", "local");
        addIfMissing("staff", "staff", "local");
        LOG.info("Data initialization complete.");
    }

    private void addIfMissing(String username, String password, String authProvider) {
        if (userRepository.findByUsername(username).isEmpty()) {
            LOG.info("Adding dummy user: {}", username);
            User user = new User();
            user.setUsername(username);
            user.setPassword(password);
            user.setAuthProvider(authProvider);
            userRepository.save(user);
        }
    }
}
