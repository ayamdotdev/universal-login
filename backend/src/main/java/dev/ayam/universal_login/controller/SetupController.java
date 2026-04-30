package dev.ayam.universal_login.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.ayam.universal_login.domain.AuthConfig;
import dev.ayam.universal_login.repository.AuthConfigRepository;
import dev.ayam.universal_login.security.CryptoService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/public/setup")
public class SetupController {

    private final AuthConfigRepository authConfigRepository;
    private final CryptoService cryptoService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SetupController(AuthConfigRepository authConfigRepository, CryptoService cryptoService) {
        this.authConfigRepository = authConfigRepository;
        this.cryptoService = cryptoService;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        List<AuthConfig> localConfigs = authConfigRepository.findByType("LOCAL");
        boolean needed = localConfigs.isEmpty();
        return Map.of("needed", needed);
    }

    @PostMapping("/database")
    public ResponseEntity<Map<String, Object>> setupDatabase(@RequestBody Map<String, Object> body) {
        String hostname = (String) body.getOrDefault("hostname", "localhost");
        String port = String.valueOf(body.getOrDefault("port", "5432"));
        String databaseType = (String) body.getOrDefault("databaseType", "h2");
        String databaseName = (String) body.getOrDefault("databaseName", "universallogin");
        String dbUsername = (String) body.getOrDefault("dbUsername", "sa");
        String dbPassword = (String) body.getOrDefault("dbPassword", "");

        String adminUsername = (String) body.getOrDefault("adminUsername", "admin");
        String adminPassword = (String) body.getOrDefault("adminPassword", "admin");
        String adminEmail = (String) body.getOrDefault("adminEmail", "");

        if (!authConfigRepository.findByType("LOCAL").isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Setup already completed"));
        }

        String jdbcUrl = buildJdbcUrl(databaseType, hostname, port, databaseName);
        DataSource dataSource = createDataSource(jdbcUrl, dbUsername, dbPassword, databaseType);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS \"users\" (" +
                    "\"ID\" UUID PRIMARY KEY, " +
                    "\"USERNAME\" VARCHAR(50) NOT NULL UNIQUE, " +
                    "\"EMAIL\" VARCHAR(255) UNIQUE, " +
                    "\"CREATED_AT\" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", "Failed to create users table: " + e.getMessage()));
        }

        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS \"user_credentials\" (" +
                    "\"USER_ID\" UUID PRIMARY KEY, " +
                    "\"PASSWORD_HASH\" TEXT NOT NULL, " +
                    "\"MFA_SECRET_ENC\" TEXT, " +
                    "\"FAILED_LOGIN_COUNT\" INT NOT NULL DEFAULT 0, " +
                    "\"LOCKOUT_UNTIL\" TIMESTAMP)");
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", "Failed to create credentials table: " + e.getMessage()));
        }

        UUID userId = UUID.randomUUID();
        try {
            jdbc.update("INSERT INTO \"users\" (\"ID\", \"USERNAME\", \"EMAIL\", \"CREATED_AT\") VALUES (?, ?, ?, ?)",
                    userId, adminUsername, adminEmail.isBlank() ? null : adminEmail, Instant.now());
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", "Failed to create admin user: " + e.getMessage()));
        }

        String passwordHash = cryptoService.hashPassword(adminPassword);
        try {
            jdbc.update("INSERT INTO \"user_credentials\" (\"USER_ID\", \"PASSWORD_HASH\", \"FAILED_LOGIN_COUNT\") VALUES (?, ?, 0)",
                    userId, passwordHash);
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", "Failed to create admin credentials: " + e.getMessage()));
        }

        try {
            var configMap = new java.util.LinkedHashMap<String, String>();
            configMap.put("description", "Primary realm");
            configMap.put("hostname", hostname);
            configMap.put("port", port);
            configMap.put("databaseType", databaseType);
            configMap.put("databaseName", databaseName);
            configMap.put("dbUsername", dbUsername);
            configMap.put("dbPassword", dbPassword);
            configMap.put("userTable", "users");
            configMap.put("usernameColumn", "USERNAME");
            configMap.put("passwordColumn", "PASSWORD_HASH");
            configMap.put("credentialTable", "user_credentials");
            configMap.put("credentialUserIdColumn", "USER_ID");
            configMap.put("mfaColumn", "MFA_SECRET_ENC");
            configMap.put("failedCountColumn", "FAILED_LOGIN_COUNT");
            configMap.put("lockoutColumn", "LOCKOUT_UNTIL");

            var configJson = objectMapper.writeValueAsString(configMap);

            AuthConfig config = new AuthConfig();
            config.setName("Primary Realm");
            config.setType("LOCAL");
            config.setEnabled(true);
            config.setConfigJson(configJson);
            config.setCreatedAt(Instant.now());
            config.setUpdatedAt(Instant.now());
            authConfigRepository.save(config);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "Failed to save realm config: " + e.getMessage()));
        }

        return ResponseEntity.ok(Map.of("message", "Setup complete", "realm", "Primary Realm"));
    }

    @PostMapping("/test-connection")
    public ResponseEntity<Map<String, Object>> testConnection(@RequestBody Map<String, Object> body) {
        String hostname = (String) body.getOrDefault("hostname", "localhost");
        String port = String.valueOf(body.getOrDefault("port", "5432"));
        String databaseType = (String) body.getOrDefault("databaseType", "h2");
        String databaseName = (String) body.getOrDefault("databaseName", "universallogin");
        String dbUsername = (String) body.getOrDefault("dbUsername", "sa");
        String dbPassword = (String) body.getOrDefault("dbPassword", "");

        String jdbcUrl = buildJdbcUrl(databaseType, hostname, port, databaseName);
        DataSource dataSource = createDataSource(jdbcUrl, dbUsername, dbPassword, databaseType);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok(Map.of("connected", true, "url", jdbcUrl));
        } catch (Exception e) {
            return ResponseEntity.ok(Map.of("connected", false, "error", e.getMessage()));
        }
    }

    private String buildJdbcUrl(String type, String host, String port, String name) {
        return switch (type.toLowerCase()) {
            case "h2" -> {
                if (host == null || host.isBlank()) yield "jdbc:h2:file:" + name;
                yield "jdbc:h2:tcp://" + host + ":" + port + "/" + name;
            }
            case "postgresql", "postgres" -> "jdbc:postgresql://" + host + ":" + port + "/" + name;
            case "mysql" -> "jdbc:mysql://" + host + ":" + port + "/" + name;
            case "mariadb" -> "jdbc:mariadb://" + host + ":" + port + "/" + name;
            case "mssql", "sqlserver" -> "jdbc:sqlserver://" + host + ":" + port + ";databaseName=" + name;
            case "oracle" -> "jdbc:oracle:thin:@" + host + ":" + port + ":" + name;
            default -> "jdbc:" + type + "://" + host + ":" + port + "/" + name;
        };
    }

    private DataSource createDataSource(String url, String user, String pass, String type) {
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setUrl(url);
        ds.setUsername(user);
        ds.setPassword(pass);
        switch (type.toLowerCase()) {
            case "postgresql", "postgres" -> ds.setDriverClassName("org.postgresql.Driver");
            case "mysql" -> ds.setDriverClassName("com.mysql.cj.jdbc.Driver");
            case "mariadb" -> ds.setDriverClassName("org.mariadb.jdbc.Driver");
            case "mssql", "sqlserver" -> ds.setDriverClassName("com.microsoft.sqlserver.jdbc.SQLServerDriver");
            case "oracle" -> ds.setDriverClassName("oracle.jdbc.OracleDriver");
            default -> ds.setDriverClassName("org.h2.Driver");
        }
        return ds;
    }
}
