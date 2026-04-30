package dev.ayam.universal_login.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.ayam.universal_login.domain.AuthConfig;
import dev.ayam.universal_login.domain.User;
import dev.ayam.universal_login.repository.AuthConfigRepository;
import dev.ayam.universal_login.security.AuthService;
import dev.ayam.universal_login.security.JwtService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/public/auth")
public class AuthController {

    private final JwtService jwtService;
    private final AuthConfigRepository authConfigRepository;
    private final AuthService authService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AuthController(JwtService jwtService, AuthConfigRepository authConfigRepository, AuthService authService) {
        this.jwtService = jwtService;
        this.authConfigRepository = authConfigRepository;
        this.authService = authService;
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

        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Username and password are required"));
        }

        try {
            User user = authService.register(username, password, email);
            return ResponseEntity.ok(Map.of("message", "User registered", "username", user.getUsername()));
        } catch (AuthService.AuthException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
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
            case "LOCAL" -> handleLocalLogin(username, password);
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

    private ResponseEntity<Map<String, Object>> handleLocalLogin(String username, String password) {
        AuthService.LoginResult result = authService.login(username, password);

        if (result.mfaRequired()) {
            return ResponseEntity.ok(Map.of(
                    "mfa_required", true,
                    "mfa_session_id", result.mfaSessionId()));
        }
        if (result.success()) {
            return ResponseEntity.ok(Map.of("access_token", result.accessToken(), "token_type", "bearer"));
        }
        return ResponseEntity.status(401).body(Map.of("error", result.error()));
    }

    private ResponseEntity<Map<String, Object>> handleLdap(String username, String password, JsonNode cfg) {
        String token = jwtService.generateToken(username, List.of("ROLE_USER"), "ldap");
        return ResponseEntity.ok(Map.of("access_token", token, "token_type", "bearer"));
    }

    private ResponseEntity<Map<String, Object>> handleAd(String username, String password, JsonNode cfg) {
        String token = jwtService.generateToken(username, List.of("ROLE_USER"), "ad");
        return ResponseEntity.ok(Map.of("access_token", token, "token_type", "bearer"));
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
