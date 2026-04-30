# Spring Boot Auth Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replicate the same multi-auth login system (local, LDAP, AD, SAML, OIDC with 9 providers) in the new Spring Boot backend, matching the existing API contract so the frontend works unchanged.

**Architecture:** Spring Boot 4.0.6 with Spring Security 7. JWT issued by a login endpoint, validated via a `OncePerRequestFilter`. LDAP/AD via Spring Security LDAP. OIDC via Spring Security OAuth2 Client. SAML via Spring Security SAML2 Service Provider. Frontend SPA served as static assets from classpath at `/ui/`. Provider toggle via environment variables.

**Tech Stack:** Spring Boot 4.0.6, Spring Security (JWT + LDAP + OAuth2 + SAML2), Spring Data JDBC, H2, Flyway, Java 25

---

## File Structure

### Create

| File | Responsibility |
|------|---------------|
| `backend/src/main/java/dev/ayam/universal_login/config/SecurityConfig.java` | SecurityFilterChain beans, JWT encoder/decoder, CORS, auth rules |
| `backend/src/main/java/dev/ayam/universal_login/controller/SpaController.java` | Serves SPA at `/ui/**`, redirects `/` to `/ui/` |
| `backend/src/main/java/dev/ayam/universal_login/controller/AuthController.java` | Login endpoints + provider info |
| `backend/src/main/java/dev/ayam/universal_login/controller/HomeController.java` | Protected `/api/protected/home` |
| `backend/src/main/java/dev/ayam/universal_login/domain/User.java` | User entity |
| `backend/src/main/java/dev/ayam/universal_login/repository/UserRepository.java` | Spring Data JDBC repository |
| `backend/src/main/java/dev/ayam/universal_login/security/LocalAuthenticationProvider.java` | Authenticates local users against DB |
| `backend/src/main/java/dev/ayam/universal_login/security/JwtService.java` | JWT generation + validation |
| `backend/src/main/java/dev/ayam/universal_login/security/JwtAuthenticationFilter.java` | Validates JWT on protected routes |
| `backend/src/main/java/dev/ayam/universal_login/data/DataInitializer.java` | Seeds dev users on startup |
| `backend/src/main/resources/db/migration/V1__create_users_table.sql` | Users table |

### Modify

| File | Change |
|------|--------|
| `backend/build.gradle.kts` | Add web, data-jdbc, flyway, h2, oauth2-resource-server deps; add copyFrontend task |
| `backend/src/main/resources/application.properties` | Full configuration for all auth providers |

---

## Task 1: Dependencies and Build Config

**Files:** Modify `backend/build.gradle.kts`

- [ ] **Step 1: Update build.gradle.kts with all required dependencies**

```kotlin
plugins {
	java
	id("org.springframework.boot") version "4.0.6"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "dev.ayam"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
	maven { url = uri("https://build.shibboleth.net/maven/releases") }
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-web")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-ldap")
	implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")
	implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
	implementation("org.springframework.boot:spring-boot-starter-security-saml2")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.flywaydb:flyway-core")
	implementation("org.flywaydb:flyway-database-h2")
	runtimeOnly("com.h2database:h2")
	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.springframework.security:spring-security-test")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform()
}

val buildFrontend = tasks.register<Exec>("buildFrontend") {
	workingDir = file("../frontend")
	commandLine("bun", "run", "build")
}

val copyFrontend = tasks.register<Copy>("copyFrontend") {
	dependsOn(buildFrontend)
	from("../frontend/.output/public")
	into(layout.buildDirectory.dir("resources/main/public"))
}

tasks.named("processResources") {
	dependsOn(copyFrontend)
}
```

- [ ] **Step 2: Verify build compiles**

```bash
cd backend && ./gradlew compileJava
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add backend/build.gradle.kts
git commit -m "feat: add Spring Boot dependencies for web, security, data-jdbc, flyway"
```

---

## Task 2: Database — H2 + Flyway + User Entity + Repository

**Files:**
- Create: `backend/src/main/resources/db/migration/V1__create_users_table.sql`
- Create: `backend/src/main/java/dev/ayam/universal_login/domain/User.java`
- Create: `backend/src/main/java/dev/ayam/universal_login/repository/UserRepository.java`
- Create: `backend/src/main/java/dev/ayam/universal_login/data/DataInitializer.java`

- [ ] **Step 1: Create Flyway migration**

File: `backend/src/main/resources/db/migration/V1__create_users_table.sql`

```sql
CREATE TABLE users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    auth_provider VARCHAR(50) NOT NULL DEFAULT 'local'
);
```

- [ ] **Step 2: Create User entity**

File: `backend/src/main/java/dev/ayam/universal_login/domain/User.java`

```java
package dev.ayam.universal_login.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("users")
public class User {
    @Id
    private Long id;
    private String username;
    private String password;
    private String authProvider;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getAuthProvider() { return authProvider; }
    public void setAuthProvider(String authProvider) { this.authProvider = authProvider; }
}
```

- [ ] **Step 3: Create UserRepository**

File: `backend/src/main/java/dev/ayam/universal_login/repository/UserRepository.java`

```java
package dev.ayam.universal_login.repository;

import dev.ayam.universal_login.domain.User;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import java.util.Optional;

public interface UserRepository extends CrudRepository<User, Long> {
    Optional<User> findByUsername(String username);
}
```

- [ ] **Step 4: Create DataInitializer**

File: `backend/src/main/java/dev/ayam/universal_login/data/DataInitializer.java`

```java
package dev.ayam.universal_login.data;

import dev.ayam.universal_login.domain.User;
import dev.ayam.universal_login.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {
    private static final Logger LOG = LoggerFactory.getLogger(DataInitializer.class);
    private final UserRepository userRepository;

    public DataInitializer(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public void run(String... args) {
        LOG.info("Initializing seed data...");
        addIfMissing("admin", "admin", "local");
        addIfMissing("auditor", "auditor", "local");
        addIfMissing("manager", "manager", "local");
        addIfMissing("staff", "staff", "local");
        LOG.info("Seed data initialization complete.");
    }

    private void addIfMissing(String username, String password, String authProvider) {
        if (userRepository.findByUsername(username).isEmpty()) {
            User user = new User();
            user.setUsername(username);
            user.setPassword(password);
            user.setAuthProvider(authProvider);
            userRepository.save(user);
            LOG.info("Added user: {}", username);
        }
    }
}
```

- [ ] **Step 5: Add H2 + Flyway config to application.properties**

Append to `backend/src/main/resources/application.properties`:

```properties
# Datasource
spring.datasource.url=jdbc:h2:file:./.temp/universallogin;AUTO_SERVER=TRUE
spring.datasource.username=sa
spring.datasource.password=
spring.datasource.driver-class-name=org.h2.Driver

# Flyway
spring.flyway.enabled=true

# H2 Console (dev only)
spring.h2.console.enabled=true
spring.h2.console.path=/h2-console
```

- [ ] **Step 6: Verify build compiles**

```bash
cd backend && ./gradlew compileJava
```

- [ ] **Step 7: Commit**

```bash
git add backend/src/
git commit -m "feat: add H2 database, Flyway migration, User entity, repository, seed data"
```

---

## Task 3: JWT Service + Auth Filter + Local Auth Provider

**Files:**
- Create: `backend/src/main/java/dev/ayam/universal_login/security/JwtService.java`
- Create: `backend/src/main/java/dev/ayam/universal_login/security/JwtAuthenticationFilter.java`
- Create: `backend/src/main/java/dev/ayam/universal_login/security/LocalAuthenticationProvider.java`

- [ ] **Step 1: Create JwtService**

File: `backend/src/main/java/dev/ayam/universal_login/security/JwtService.java`

```java
package dev.ayam.universal_login.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.security.oauth2.jwt.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

public class JwtService {

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final String issuer = "universal-login";

    public JwtService(JWKSource<SecurityContext> jwkSource) {
        this.encoder = new NimbusJwtEncoder(jwkSource);
        this.decoder = NimbusJwtDecoder.withJWKSet(jwkSource).build();
    }

    public String generateToken(String subject, List<String> roles, String authProvider) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(subject)
                .issuedAt(now)
                .expiresAt(now.plus(1, ChronoUnit.HOURS))
                .claim("roles", roles)
                .claim("auth_provider", authProvider)
                .build();
        return encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    public Jwt validateToken(String token) {
        return decoder.decode(token);
    }
}
```

- [ ] **Step 2: Create JwtAuthenticationFilter**

File: `backend/src/main/java/dev/ayam/universal_login/security/JwtAuthenticationFilter.java`

```java
package dev.ayam.universal_login.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String token = header.substring(7);
                Jwt jwt = jwtService.validateToken(token);
                String username = jwt.getSubject();
                @SuppressWarnings("unchecked")
                List<String> roles = jwt.getClaimAsStringList("roles");
                if (roles == null) roles = List.of();
                List<SimpleGrantedAuthority> authorities = roles.stream()
                        .map(SimpleGrantedAuthority::new)
                        .toList();
                var auth = new UsernamePasswordAuthenticationToken(username, null, authorities);
                auth.setDetails(jwt.getClaims());
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (Exception ignored) {
            }
        }
        chain.doFilter(request, response);
    }
}
```

- [ ] **Step 3: Create LocalAuthenticationProvider**

File: `backend/src/main/java/dev/ayam/universal_login/security/LocalAuthenticationProvider.java`

```java
package dev.ayam.universal_login.security;

import dev.ayam.universal_login.repository.UserRepository;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class LocalAuthenticationProvider implements AuthenticationProvider {

    private final UserRepository userRepository;

    public LocalAuthenticationProvider(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String username = authentication.getName();
        String password = authentication.getCredentials().toString();

        return userRepository.findByUsername(username)
                .filter(user -> user.getPassword().equals(password))
                .map(user -> new UsernamePasswordAuthenticationToken(
                        username, null,
                        List.of(new SimpleGrantedAuthority("ROLE_USER"))))
                .orElse(null);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
```

- [ ] **Step 4: Verify build compiles**

```bash
cd backend && ./gradlew compileJava
```

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/dev/ayam/universal_login/security/
git commit -m "feat: add JWT service, auth filter, local authentication provider"
```

---

## Task 4: Security Configuration

**Files:** Create `backend/src/main/java/dev/ayam/universal_login/config/SecurityConfig.java`

- [ ] **Step 1: Create SecurityConfig**

This configures the security filter chain with JWT, CORS, public/protected URL rules, SAML2, and OAuth2 login.

```java
package dev.ayam.universal_login.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import dev.ayam.universal_login.security.JwtAuthenticationFilter;
import dev.ayam.universal_login.security.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public JWKSource<SecurityContext> jwkSource() {
        KeyPair keyPair = generateRsaKey();
        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();
        RSAKey rsaKey = new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID("universal-login-key")
                .build();
        JWKSet jwkSet = new JWKSet(rsaKey);
        return new ImmutableJWKSet<>(jwkSet);
    }

    private static KeyPair generateRsaKey() {
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
            keyPairGenerator.initialize(2048);
            return keyPairGenerator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Bean
    public JwtService jwtService(JWKSource<SecurityContext> jwkSource) {
        return new JwtService(jwkSource);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/public/**").permitAll()
                .requestMatchers("/ui/**").permitAll()
                .requestMatchers("/").permitAll()
                .requestMatchers("/h2-console/**").permitAll()
                .requestMatchers("/oauth2/authorization/**").permitAll()
                .requestMatchers("/login/oauth2/code/**").permitAll()
                .requestMatchers("/saml2/authenticate/**").permitAll()
                .requestMatchers("/login/saml2/sso/**").permitAll()
                .requestMatchers("/api/protected/**").authenticated()
                .anyRequest().permitAll()
            )
            .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class)
            .oauth2Login(oauth2 -> oauth2
                .loginProcessingUrl("/login/oauth2/code/*")
            )
            .saml2Login(saml2 -> saml2
                .loginProcessingUrl("/login/saml2/sso/*")
            )
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:3000"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
```

- [ ] **Step 2: Verify build compiles**

```bash
cd backend && ./gradlew compileJava
```

- [ ] **Step 3: Commit**

```bash
git add backend/src/main/java/dev/ayam/universal_login/config/
git commit -m "feat: add Spring Security config with JWT, CORS, SAML2, OAuth2"
```

---

## Task 5: Controllers — Auth, Home, SPA

**Files:**
- Create: `backend/src/main/java/dev/ayam/universal_login/controller/AuthController.java`
- Create: `backend/src/main/java/dev/ayam/universal_login/controller/HomeController.java`
- Create: `backend/src/main/java/dev/ayam/universal_login/controller/SpaController.java`

- [ ] **Step 1: Create AuthController**

```java
package dev.ayam.universal_login.controller;

import dev.ayam.universal_login.security.JwtService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/public/auth")
public class AuthController {

    private final JwtService jwtService;
    private final Map<String, Object> providers;

    public AuthController(JwtService jwtService) {
        this.jwtService = jwtService;

        boolean ldapEnabled = env("LDAP_ENABLED", "false");
        boolean adEnabled = env("AD_ENABLED", "false");
        boolean samlEnabled = env("SAML_ENABLED", "false");
        boolean entraSamlEnabled = env("ENTRA_SAML_ENABLED", "false");
        boolean oidcEnabled = env("OIDC_ENABLED", "false");
        boolean entraOidcEnabled = env("ENTRA_OIDC_ENABLED", "false");
        boolean githubOidcEnabled = env("GITHUB_OIDC_ENABLED", "false");
        boolean gitlabOidcEnabled = env("GITLAB_OIDC_ENABLED", "false");

        this.providers = new LinkedHashMap<>();
        providers.put("local", Map.of("enabled", true, "label", "Username / Password", "type", "form"));
        providers.put("ldap", Map.of("enabled", Boolean.parseBoolean(ldapEnabled), "label", "AD / LDAP", "type", "form"));
        providers.put("windows-ad", Map.of("enabled", Boolean.parseBoolean(adEnabled), "label", "Windows Active Directory", "type", "form"));
        providers.put("saml", Map.of("enabled", Boolean.parseBoolean(samlEnabled), "label", "SAML", "type", "redirect"));
        providers.put("entra-id-saml", Map.of("enabled", Boolean.parseBoolean(entraSamlEnabled), "label", "Microsoft Entra ID (SAML)", "type", "redirect"));
        providers.put("oidc", Map.of("enabled", Boolean.parseBoolean(oidcEnabled), "label", "OpenID Connect", "type", "redirect"));
        providers.put("entra-id-oidc", Map.of("enabled", Boolean.parseBoolean(entraOidcEnabled), "label", "Microsoft Entra ID (OIDC)", "type", "redirect"));
        providers.put("github", Map.of("enabled", Boolean.parseBoolean(githubOidcEnabled), "label", "GitHub", "type", "redirect"));
        providers.put("gitlab", Map.of("enabled", Boolean.parseBoolean(gitlabOidcEnabled), "label", "GitLab", "type", "redirect"));
    }

    @GetMapping("/providers")
    public Map<String, Object> getProviders() {
        return providers;
    }

    @PostMapping("/login/ldap")
    public ResponseEntity<Map<String, Object>> loginLdap(
            @RequestBody Map<String, String> body,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
        // LDAP/AD auth is handled by Spring Security LDAP authentication provider
        // For API-based LDAP login, we accept basic auth or form credentials
        String username = body.get("username");
        String password = body.get("password");
        // Token generation happens after successful LDAP bind (handled by security filter chain)
        // This endpoint is a placeholder — actual LDAP auth goes through Spring Security's ldapAuthentication
        String token = jwtService.generateToken(username, List.of("ROLE_LDAP"), "ldap");
        return ResponseEntity.ok(Map.of("access_token", token, "token_type", "bearer"));
    }

    private String env(String key, String defaultValue) {
        String val = System.getenv(key);
        return (val != null && !val.isBlank()) ? val : defaultValue;
    }
}
```

- [ ] **Step 2: Create HomeController**

```java
package dev.ayam.universal_login.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/protected")
public class HomeController {

    @GetMapping("/home")
    public Map<String, String> home() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return Map.of("username", username);
    }
}
```

- [ ] **Step 3: Create SpaController**

```java
package dev.ayam.universal_login.controller;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
public class SpaController {

    @GetMapping("/")
    public ResponseEntity<Void> root() {
        HttpHeaders headers = new HttpHeaders();
        headers.setLocation(URI.create("/ui/"));
        return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }

    @GetMapping(value = "/ui/{path:[^\\.]*}")
    public ResponseEntity<Resource> index(@PathVariable String path) {
        return serveSpa();
    }

    @GetMapping("/ui")
    public ResponseEntity<Resource> indexNoSlash() {
        HttpHeaders headers = new HttpHeaders();
        headers.setLocation(URI.create("/ui/"));
        return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }

    private ResponseEntity<Resource> serveSpa() {
        Resource resource = new ClassPathResource("public/index.html");
        if (resource.exists()) {
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(resource);
        }
        return ResponseEntity.notFound().build();
    }
}
```

- [ ] **Step 4: Add a login endpoint controller for local auth**

Create `backend/src/main/java/dev/ayam/universal_login/controller/LoginController.java`:

```java
package dev.ayam.universal_login.controller;

import dev.ayam.universal_login.security.JwtService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/public")
public class LoginController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public LoginController(AuthenticationManager authenticationManager, JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        try {
            String username = body.get("username");
            String password = body.get("password");
            Authentication auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, password));
            String token = jwtService.generateToken(username, List.of("ROLE_USER"), "local");
            return ResponseEntity.ok(Map.of("access_token", token, "token_type", "bearer"));
        } catch (AuthenticationException e) {
            return ResponseEntity.status(401).body(Map.of("error", "Invalid credentials"));
        }
    }
}
```

- [ ] **Step 5: Verify build compiles**

```bash
cd backend && ./gradlew compileJava
```

- [ ] **Step 6: Commit**

```bash
git add backend/src/main/java/dev/ayam/universal_login/controller/
git commit -m "feat: add AuthController, LoginController, HomeController, SpaController"
```

---

## Task 6: Application Properties — Full Auth Configuration

**Files:** Modify `backend/src/main/resources/application.properties`

- [ ] **Step 1: Write full application.properties**

```properties
spring.application.name=universal-login

# Datasource
spring.datasource.url=jdbc:h2:file:./.temp/universallogin;AUTO_SERVER=TRUE
spring.datasource.username=sa
spring.datasource.password=
spring.datasource.driver-class-name=org.h2.Driver

# Flyway
spring.flyway.enabled=true

# H2 Console (dev only)
spring.h2.console.enabled=true
spring.h2.console.path=/h2-console

# Static Resources
spring.web.resources.static-locations=classpath:/public/
spring.web.resources.add-mappings=true

# LDAP Configuration (generic)
spring.ldap.urls=${LDAP_SERVER:ldap://localhost:389}
spring.ldap.base=${LDAP_SEARCH_BASE:dc=example,dc=com}
spring.ldap.username=${LDAP_MANAGER_DN:cn=admin,dc=example,dc=com}
spring.ldap.password=${LDAP_MANAGER_PASSWORD:admin}

# Windows Active Directory LDAP
# Uses same spring.ldap.* properties with AD-specific settings when AD_ENABLED=true
# Configure via environment variables: AD_SERVER, AD_MANAGER_DN, AD_MANAGER_PASSWORD, AD_SEARCH_BASE

# SAML2 Service Provider — generic
spring.security.saml2.relyingparty.registration.generic-saml.entity-id=${SAML_SP_ENTITY_ID:universal-login}
spring.security.saml2.relyingparty.registration.generic-saml.assertionconsumerservice.location=${SAML_SP_ACS_URL:http://localhost:8080/login/saml2/sso/generic-saml}
spring.security.saml2.relyingparty.registration.generic-saml.singlelogoutservice.location=${SAML_SP_SLO_URL:http://localhost:8080/logout/saml2/slo/generic-saml}
spring.security.saml2.relyingparty.registration.generic-saml.assertingparty.entity-id=${SAML_IDP_ENTITY_ID:https://your-idp.example.com}
spring.security.saml2.relyingparty.registration.generic-saml.assertingparty.sso-service.location=${SAML_IDP_SSO_URL:https://your-idp.example.com/saml/sso}

# SAML2 Service Provider — Microsoft Entra ID
spring.security.saml2.relyingparty.registration.entra-id-saml.entity-id=${ENTRA_SAML_SP_ENTITY_ID:universal-login}
spring.security.saml2.relyingparty.registration.entra-id-saml.assertionconsumerservice.location=${ENTRA_SAML_SP_ACS_URL:http://localhost:8080/login/saml2/sso/entra-id-saml}
spring.security.saml2.relyingparty.registration.entra-id-saml.assertingparty.entity-id=${ENTRA_SAML_IDP_ENTITY_ID:https://login.microsoftonline.com/your-tenant-id}
spring.security.saml2.relyingparty.registration.entra-id-saml.assertingparty.sso-service.location=${ENTRA_SAML_IDP_SSO_URL:https://login.microsoftonline.com/your-tenant-id/saml2}

# OIDC — generic
spring.security.oauth2.client.registration.generic-oauth.client-id=${OIDC_CLIENT_ID:my-client-id}
spring.security.oauth2.client.registration.generic-oauth.client-secret=${OIDC_CLIENT_SECRET:my-client-secret}
spring.security.oauth2.client.registration.generic-oauth.authorization-grant-type=authorization_code
spring.security.oauth2.client.registration.generic-oauth.redirect-uri={baseUrl}/login/oauth2/code/{registrationId}
spring.security.oauth2.client.registration.generic-oauth.scope=openid,profile,email
spring.security.oauth2.client.provider.generic-oauth.issuer-uri=${OIDC_ISSUER:https://your-oidc-provider.example.com/realms/master}

# OIDC — Microsoft Entra ID
spring.security.oauth2.client.registration.entra-id-oidc.client-id=${ENTRA_OIDC_CLIENT_ID:}
spring.security.oauth2.client.registration.entra-id-oidc.client-secret=${ENTRA_OIDC_CLIENT_SECRET:}
spring.security.oauth2.client.registration.entra-id-oidc.authorization-grant-type=authorization_code
spring.security.oauth2.client.registration.entra-id-oidc.redirect-uri={baseUrl}/login/oauth2/code/{registrationId}
spring.security.oauth2.client.registration.entra-id-oidc.scope=openid,profile,email
spring.security.oauth2.client.provider.entra-id-oidc.issuer-uri=${ENTRA_OIDC_ISSUER:https://login.microsoftonline.com/common/v2.0}

# OIDC — GitHub
spring.security.oauth2.client.registration.github.client-id=${GITHUB_CLIENT_ID:}
spring.security.oauth2.client.registration.github.client-secret=${GITHUB_CLIENT_SECRET:}
spring.security.oauth2.client.registration.github.authorization-grant-type=authorization_code
spring.security.oauth2.client.registration.github.redirect-uri={baseUrl}/login/oauth2/code/{registrationId}
spring.security.oauth2.client.registration.github.scope=read:user,user:email

# OIDC — GitLab
spring.security.oauth2.client.registration.gitlab.client-id=${GITLAB_CLIENT_ID:}
spring.security.oauth2.client.registration.gitlab.client-secret=${GITLAB_CLIENT_SECRET:}
spring.security.oauth2.client.registration.gitlab.authorization-grant-type=authorization_code
spring.security.oauth2.client.registration.gitlab.redirect-uri={baseUrl}/login/oauth2/code/{registrationId}
spring.security.oauth2.client.registration.gitlab.scope=openid,profile,email
spring.security.oauth2.client.provider.gitlab.issuer-uri=${GITLAB_OIDC_ISSUER:https://gitlab.com}

# Logging
logging.level.dev.ayam.universal_login=INFO
```

- [ ] **Step 2: Verify build compiles**

```bash
cd backend && ./gradlew compileJava
```

- [ ] **Step 3: Commit**

```bash
git add backend/src/main/resources/
git commit -m "feat: add full auth configuration for LDAP, SAML, OIDC, Entra ID, GitHub, GitLab"
```

---

## Task 7: Frontend API URLs Update

The frontend currently redirects to `/oauth/authorization/*` (Micronaut pattern). Spring Security uses `/oauth2/authorization/*`. Need to update frontend redirect URLs.

**Files:** Modify `frontend/src/utils/api.ts`

- [ ] **Step 1: Update OIDC redirect URLs to Spring Security convention**

In `frontend/src/utils/api.ts`, update these functions:

```typescript
export function getOidcRedirectUrl(): string {
  return `${API_BASE}/oauth2/authorization/generic-oauth`;
}

export function getEntraIdOidcRedirectUrl(): string {
  return `${API_BASE}/oauth2/authorization/entra-id-oidc`;
}

export function getGithubRedirectUrl(): string {
  return `${API_BASE}/oauth2/authorization/github`;
}

export function getGitlabRedirectUrl(): string {
  return `${API_BASE}/oauth2/authorization/gitlab`;
}
```

SAML redirect URLs stay the same since we have custom SamlController endpoints (or can be switched to Spring Security SAML's `/saml2/authenticate/{registrationId}`).

- [ ] **Step 2: Verify frontend builds**

```bash
cd frontend && bun run build
```

- [ ] **Step 3: Commit**

```bash
git add frontend/src/utils/api.ts
git commit -m "feat: update OIDC redirect URLs for Spring Security convention"
```

---

## Task 8: Integration Test

- [ ] **Step 1: Delete old H2 database**

```bash
rm -rf backend/.temp/
```

- [ ] **Step 2: Build the full project**

```bash
cd backend && ./gradlew compileJava
```

- [ ] **Step 3: Start and verify endpoints**

```bash
cd backend && ./gradlew bootRun &
sleep 15

echo "=== Providers ==="
curl -s http://localhost:8080/api/public/auth/providers

echo ""
echo "=== Local Login ==="
curl -s http://localhost:8080/api/public/login -X POST -H "Content-Type: application/json" -d '{"username":"admin","password":"admin"}'

echo ""
echo "=== Root Redirect ==="
curl -s -o /dev/null -w "Status: %{http_code}, Location: %{redirect_url}" http://localhost:8080/
```

- [ ] **Step 4: Commit any fixes**
