package dev.ayam.universal_login.controller;

import dev.ayam.universal_login.domain.User;
import dev.ayam.universal_login.repository.UserRepository;
import dev.ayam.universal_login.security.AuthService;
import java.util.Map;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/protected/mfa")
public class MfaController {

    private final AuthService authService;
    private final UserRepository userRepository;

    public MfaController(AuthService authService, UserRepository userRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
    }

    @GetMapping("/setup")
    public ResponseEntity<Map<String, Object>> setupMfa(Principal principal) {
        User user = userRepository.findByUsername(principal.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(404).body(Map.of("error", "User not found"));
        }

        AuthService.MfaSetupResult result = authService.setupMfa(user.getId());
        return ResponseEntity.ok(Map.of(
                "secret", result.secret(),
                "otpauth_url", result.otpAuthUrl()));
    }

    @PostMapping("/verify-setup")
    public ResponseEntity<Map<String, Object>> verifyMfaSetup(Principal principal, @RequestBody Map<String, String> body) {
        User user = userRepository.findByUsername(principal.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(404).body(Map.of("error", "User not found"));
        }

        String code = body.get("code");
        if (code == null || code.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Code required"));
        }

        boolean valid = authService.verifyMfaSetup(user.getId(), code);
        if (valid) {
            return ResponseEntity.ok(Map.of("message", "MFA enabled successfully"));
        }
        return ResponseEntity.status(401).body(Map.of("error", "Invalid code. MFA not enabled."));
    }
}
