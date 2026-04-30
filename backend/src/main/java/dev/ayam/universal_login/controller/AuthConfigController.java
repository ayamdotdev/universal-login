package dev.ayam.universal_login.controller;

import dev.ayam.universal_login.domain.AuthConfig;
import dev.ayam.universal_login.repository.AuthConfigRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/protected/auth-config")
public class AuthConfigController {

    private final AuthConfigRepository repository;

    public AuthConfigController(AuthConfigRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<AuthConfig> list() {
        return (List<AuthConfig>) repository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<AuthConfig> get(@PathVariable Long id) {
        return repository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public AuthConfig create(@RequestBody AuthConfig config) {
        config.setCreatedAt(Instant.now());
        config.setUpdatedAt(Instant.now());
        if (config.getEnabled() == null) config.setEnabled(true);
        return repository.save(config);
    }

    @PutMapping("/{id}")
    public ResponseEntity<AuthConfig> update(@PathVariable Long id, @RequestBody AuthConfig config) {
        return repository.findById(id)
                .map(existing -> {
                    existing.setName(config.getName());
                    existing.setType(config.getType());
                    existing.setEnabled(config.getEnabled());
                    existing.setConfigJson(config.getConfigJson());
                    existing.setUpdatedAt(Instant.now());
                    return ResponseEntity.ok(repository.save(existing));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (repository.existsById(id)) {
            repository.deleteById(id);
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }
}
