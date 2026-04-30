package dev.ayam.universal_login.repository;

import dev.ayam.universal_login.domain.AuthConfig;
import java.util.List;
import org.springframework.data.repository.CrudRepository;

public interface AuthConfigRepository extends CrudRepository<AuthConfig, Long> {
    List<AuthConfig> findByEnabledTrue();
    List<AuthConfig> findByType(String type);
    List<AuthConfig> findByEnabledTrueAndType(String type);
}
