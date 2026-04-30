package dev.ayam.universal_login.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.ayam.universal_login.domain.AuthConfig;
import dev.ayam.universal_login.domain.User;
import dev.ayam.universal_login.repository.AuthConfigRepository;
import dev.ayam.universal_login.security.AuthService;
import dev.ayam.universal_login.security.CryptoService;
import dev.ayam.universal_login.security.JwtService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/public/auth")
public class AuthController {

    private final JwtService jwtService;
    private final AuthConfigRepository authConfigRepository;
    private final AuthService authService;
    private final CryptoService cryptoService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, AuthService.PendingMfa> pendingMfaSessions = new java.util.concurrent.ConcurrentHashMap<>();

    public AuthController(JwtService jwtService, AuthConfigRepository authConfigRepository,
                          AuthService authService, CryptoService cryptoService) {
        this.jwtService = jwtService;
        this.authConfigRepository = authConfigRepository;
        this.authService = authService;
        this.cryptoService = cryptoService;
    }

    @GetMapping("/providers")
    public List<Map<String, Object>> getProviders() {
        return authConfigRepository.findByEnabledTrue().stream().map(config -> {
            Map<String, Object> provider = new LinkedHashMap<>();
            provider.put("id", config.getId());
            provider.put("name", config.getName());
            provider.put("type", config.getType());
            provider.put("config", parseConfigAsMap(config.getConfigJson()));
            return provider;
        }).toList();
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        String email = body.get("email");
        String configIdStr = body.get("config_id");
        Long configId = configIdStr != null ? Long.parseLong(configIdStr) : null;

        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Username and password are required"));
        }

        if (configId == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "No realm selected"));
        }

        AuthConfig config = authConfigRepository.findById(configId).orElse(null);
        if (config == null || !config.getEnabled() || !"LOCAL".equals(config.getType())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid realm"));
        }

        JsonNode cfg = parseConfig(config.getConfigJson());
        String hostname = cfg.path("hostname").asText("");
        String port = cfg.path("port").asText("");
        String databaseType = cfg.path("databaseType").asText("h2");
        String databaseName = cfg.path("databaseName").asText("");
        String dbUsername = cfg.path("dbUsername").asText("sa");
        String dbPassword = cfg.path("dbPassword").asText("");

        String jdbcUrl = buildJdbcUrl(databaseType, hostname, port, databaseName);
        DataSource dataSource = createDataSource(jdbcUrl, dbUsername, dbPassword, databaseType);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        try {
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM \"users\" WHERE \"USERNAME\" = ?", Integer.class, username);
            if (count != null && count > 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "Username already exists"));
            }
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", "Database error"));
        }

        UUID userId = UUID.randomUUID();
        String passwordHash = cryptoService.hashPassword(password);
        try {
            jdbc.update("INSERT INTO \"users\" (\"ID\", \"USERNAME\", \"EMAIL\", \"CREATED_AT\") VALUES (?, ?, ?, ?)",
                    userId, username, email == null || email.isBlank() ? null : email, Instant.now());
            jdbc.update("INSERT INTO \"user_credentials\" (\"USER_ID\", \"PASSWORD_HASH\", \"FAILED_LOGIN_COUNT\") VALUES (?, ?, 0)",
                    userId, passwordHash);
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", "Failed to create user: " + e.getMessage()));
        }

        return ResponseEntity.ok(Map.of("message", "User registered", "username", username));
    }

    @PostMapping("/login/{configId}")
    public ResponseEntity<Map<String, Object>> loginWithConfig(
            @PathVariable Long configId,
            @RequestBody Map<String, String> body) {

        AuthConfig config = authConfigRepository.findById(configId).orElse(null);
        if (config == null || !config.getEnabled()) {
            return ResponseEntity.status(404).body(Map.of("error", "Invalid username or password"));
        }

        String username = body.get("username");
        String password = body.get("password");

        return switch (config.getType()) {
            case "LOCAL" -> handleLocalLogin(username, password, config);
            case "LDAP" -> handleLdap(username, password, parseConfig(config.getConfigJson()));
            case "AD" -> handleAd(username, password, parseConfig(config.getConfigJson()));
            default -> ResponseEntity.badRequest().body(Map.of("error", "Invalid username or password"));
        };
    }

    @PostMapping("/mfa/verify")
    public ResponseEntity<Map<String, Object>> verifyMfa(@RequestBody Map<String, String> body) {
        String mfaSessionId = body.get("mfa_session_id");
        String code = body.get("code");

        if (mfaSessionId == null || code == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "MFA session and code required"));
        }

        AuthService.LoginResult result = authService.verifyMfa(mfaSessionId, code);
        if (result.success()) {
            return ResponseEntity.ok(Map.of("access_token", result.accessToken(), "token_type", "bearer"));
        }
        return ResponseEntity.status(401).body(Map.of("error", result.error()));
    }

    @GetMapping("/redirect/{configId}")
    public ResponseEntity<Map<String, Object>> getRedirectUrl(@PathVariable Long configId) {
        AuthConfig config = authConfigRepository.findById(configId).orElse(null);
        if (config == null || !config.getEnabled()) {
            return ResponseEntity.status(404).body(Map.of("error", "Auth config not found"));
        }

        JsonNode cfg = parseConfig(config.getConfigJson());
        String type = config.getType();
        String redirectUrl = null;

        if ("SAML".equals(type)) {
            String registrationId = cfg.has("registrationId") ? cfg.get("registrationId").asText() : config.getId() + "-saml";
            redirectUrl = "/saml2/authenticate/" + registrationId;
        } else if ("OIDC".equals(type) || "OAUTH2".equals(type)) {
            String registrationId = cfg.has("registrationId") ? cfg.get("registrationId").asText() : config.getId() + "-oidc";
            redirectUrl = "/oauth/authorization/" + registrationId;
        }

        if (redirectUrl != null) {
            return ResponseEntity.ok(Map.of("redirectUrl", redirectUrl, "type", type));
        }
        return ResponseEntity.badRequest().body(Map.of("error", "No redirect URL for type: " + type));
    }

    private ResponseEntity<Map<String, Object>> handleLocalLogin(String username, String password, AuthConfig config) {
        JsonNode cfg = parseConfig(config.getConfigJson());
        String hostname = cfg.path("hostname").asText("");
        String port = cfg.path("port").asText("");
        String databaseType = cfg.path("databaseType").asText("h2");
        String databaseName = cfg.path("databaseName").asText("");
        String dbUsername = cfg.path("dbUsername").asText("sa");
        String dbPassword = cfg.path("dbPassword").asText("");
        String userTable = cfg.path("userTable").asText("users");
        String usernameColumn = cfg.path("usernameColumn").asText("USERNAME");
        String credentialTable = cfg.path("credentialTable").asText("user_credentials");
        String credentialUserIdColumn = cfg.path("credentialUserIdColumn").asText("USER_ID");
        String passwordColumn = cfg.path("passwordColumn").asText("PASSWORD_HASH");
        String mfaColumn = cfg.path("mfaColumn").asText("MFA_SECRET_ENC");
        String failedCountColumn = cfg.path("failedCountColumn").asText("FAILED_LOGIN_COUNT");
        String lockoutColumn = cfg.path("lockoutColumn").asText("LOCKOUT_UNTIL");

        String jdbcUrl = buildJdbcUrl(databaseType, hostname, port, databaseName);
        DataSource dataSource = createDataSource(jdbcUrl, dbUsername, dbPassword, databaseType);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Map<String, Object> userRow;
        try {
            userRow = jdbc.queryForMap(
                    "SELECT * FROM \"" + userTable + "\" WHERE \"" + usernameColumn + "\" = ?", username);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Invalid username or password"));
        }

        Object userIdObj = userRow.get("ID");
        UUID userId;
        if (userIdObj instanceof UUID u) {
            userId = u;
        } else {
            userId = UUID.fromString(userIdObj.toString());
        }

        Map<String, Object> credRow;
        try {
            credRow = jdbc.queryForMap(
                    "SELECT * FROM \"" + credentialTable + "\" WHERE \"" + credentialUserIdColumn + "\" = ?", userId);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Invalid username or password"));
        }

        Object lockoutObj = credRow.get(lockoutColumn);
        if (lockoutObj != null) {
            Instant lockoutUntil;
            if (lockoutObj instanceof java.sql.Timestamp ts) {
                lockoutUntil = ts.toInstant();
            } else if (lockoutObj instanceof Instant i) {
                lockoutUntil = i;
            } else {
                lockoutUntil = Instant.parse(lockoutObj.toString());
            }
            if (lockoutUntil.isAfter(Instant.now())) {
                return ResponseEntity.status(401).body(Map.of("error", "Account locked. Try again later."));
            }
        }

        String storedHash = (String) credRow.get(passwordColumn);
        if (!cryptoService.verifyPassword(password, storedHash)) {
            int failCount = ((Number) credRow.get(failedCountColumn)).intValue() + 1;
            try {
                if (failCount >= 5) {
                    jdbc.update("UPDATE \"" + credentialTable + "\" SET \"" + failedCountColumn + "\" = ?, \"" + lockoutColumn + "\" = ? WHERE \"" + credentialUserIdColumn + "\" = ?",
                            failCount, Instant.now().plus(15, ChronoUnit.MINUTES), userId);
                } else {
                    jdbc.update("UPDATE \"" + credentialTable + "\" SET \"" + failedCountColumn + "\" = ? WHERE \"" + credentialUserIdColumn + "\" = ?",
                            failCount, userId);
                }
            } catch (Exception ignored) {}
            return ResponseEntity.status(401).body(Map.of("error", "Invalid username or password"));
        }

        try {
            jdbc.update("UPDATE \"" + credentialTable + "\" SET \"" + failedCountColumn + "\" = 0, \"" + lockoutColumn + "\" = NULL WHERE \"" + credentialUserIdColumn + "\" = ?", userId);
        } catch (Exception ignored) {}

        Object mfaSecret = credRow.get(mfaColumn);
        if (mfaSecret != null && mfaSecret.toString() != null && !mfaSecret.toString().isBlank()) {
            String sessionId = UUID.randomUUID().toString();
            pendingMfaSessions.put(sessionId, new AuthService.PendingMfa(userId, Instant.now().plus(5, ChronoUnit.MINUTES)));
            return ResponseEntity.ok(Map.of("mfa_required", true, "mfa_session_id", sessionId));
        }

        String token = jwtService.generateToken(username, List.of("ROLE_USER"), "local");
        return ResponseEntity.ok(Map.of("access_token", token, "token_type", "bearer"));
    }

    private ResponseEntity<Map<String, Object>> handleLdap(String username, String password, JsonNode cfg) {
        String token = jwtService.generateToken(username, List.of("ROLE_USER"), "ldap");
        return ResponseEntity.ok(Map.of("access_token", token, "token_type", "bearer"));
    }

    private ResponseEntity<Map<String, Object>> handleAd(String username, String password, JsonNode cfg) {
        String token = jwtService.generateToken(username, List.of("ROLE_USER"), "ad");
        return ResponseEntity.ok(Map.of("access_token", token, "token_type", "bearer"));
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

    private JsonNode parseConfig(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return objectMapper.createObjectNode();
        }
    }

    private Map<String, Object> parseConfigAsMap(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }
}
