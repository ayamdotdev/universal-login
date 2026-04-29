# Multi-Auth Login Page Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Create a unified login page offering 4 auth methods (local, LDAP, SAML, OIDC) with backend support for each.

**Architecture:** The frontend login page shows 4 auth method tabs. Local and LDAP use form-based POST to backend endpoints. SAML and OIDC use redirect-based flows where the frontend redirects to a backend URL, which then redirects to the external IdP. All methods issue the same JWT upon success. Backend uses Micronaut Security's pluggable authentication providers.

**Tech Stack:** SolidStart (frontend), Micronaut Security + JWT (backend), Micronaut Security LDAP (LDAP), Micronaut Security OAuth2 (OIDC), OpenSAML (SAML)

---

## File Structure

### Frontend (create/modify)

| File | Responsibility |
|------|---------------|
| `frontend/src/routes/public/login.tsx` | **Modify** — Complete redesign with 4 auth method tabs |
| `frontend/src/utils/api.ts` | **Modify** — Add `loginLdap()` function, add OIDC/SAML redirect helpers |

### Backend (create)

| File | Responsibility |
|------|---------------|
| `backend/src/main/resources/db/migration/V2__add-auth-provider-column.sql` | Add `auth_provider` column to users table |
| `backend/src/main/java/backend/security/AuthenticationProviderLdap.java` | LDAP authentication provider delegating to Micronaut LDAP |
| `backend/src/main/java/backend/controller/SamlController.java` | SAML SP-initiated SSO redirect + ACS callback endpoint |
| `backend/src/main/java/backend/controller/AuthController.java` | LDAP login endpoint + auth provider info endpoint |

### Backend (modify)

| File | Responsibility |
|------|---------------|
| `backend/gradle/libs.versions.toml` | Add LDAP, OAuth2, OpenSAML dependencies |
| `backend/build.gradle.kts` | Add new dependency references |
| `backend/src/main/resources/application.properties` | Add LDAP, OIDC, SAML configuration sections |
| `backend/src/main/java/backend/domain/User.java` | Add `authProvider` field |
| `backend/src/main/java/backend/data/DataInitializer.java` | Add `authProvider` values to seed data |
| `backend/src/main/java/backend/security/AuthenticationProviderUserPassword.java` | Populate `auth_provider` attribute on success |

---

## Task 1: Database Migration — Auth Provider Column

**Files:**
- Create: `backend/src/main/resources/db/migration/V2__add-auth-provider-column.sql`
- Modify: `backend/src/main/java/backend/domain/User.java`
- Modify: `backend/src/main/java/backend/data/DataInitializer.java`

- [ ] **Step 1: Create the Flyway migration**

```sql
-- backend/src/main/resources/db/migration/V2__add-auth-provider-column.sql
ALTER TABLE users ADD COLUMN auth_provider VARCHAR(50) NOT NULL DEFAULT 'local';
```

- [ ] **Step 2: Update User domain entity — add authProvider field**

Add to `backend/src/main/java/backend/domain/User.java`:

```java
private String authProvider;

public String getAuthProvider() {
    return authProvider;
}

public void setAuthProvider(String authProvider) {
    this.authProvider = authProvider;
}
```

- [ ] **Step 3: Update DataInitializer — set auth_provider on seed users**

In `backend/src/main/java/backend/data/DataInitializer.java`, change `addIfMissing` to accept and set the provider:

```java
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
```

- [ ] **Step 4: Delete old H2 database so Flyway re-runs**

```bash
rm -f backend/.temp/universallogin.mv.db backend/.temp/universallogin.trace.db
```

- [ ] **Step 5: Build and verify migration runs**

```bash
cd backend && ./gradlew run &
sleep 10 && curl -s http://localhost:8080/api/public/login -X POST -H "Content-Type: application/json" -d '{"username":"admin","password":"admin"}' && kill %1
```

Expected: JWT token returned. No Flyway errors in logs.

- [ ] **Step 6: Commit**

```bash
git add backend/src/main/resources/db/migration/V2__add-auth-provider-column.sql backend/src/main/java/backend/domain/User.java backend/src/main/java/backend/data/DataInitializer.java
git commit -m "feat: add auth_provider column to users table"
```

---

## Task 2: Backend — LDAP Authentication

**Files:**
- Modify: `backend/gradle/libs.versions.toml`
- Modify: `backend/build.gradle.kts`
- Create: `backend/src/main/java/backend/security/AuthenticationProviderLdap.java`
- Create: `backend/src/main/java/backend/controller/AuthController.java`
- Modify: `backend/src/main/resources/application.properties`

- [ ] **Step 1: Add Micronaut Security LDAP dependency to version catalog**

Add to `backend/gradle/libs.versions.toml` under `[libraries]`:

```toml
micronaut-security-ldap = { group = "io.micronaut.security", name = "micronaut-security-ldap" }
```

- [ ] **Step 2: Add dependency to build.gradle.kts**

Add to `dependencies { ... }` in `backend/build.gradle.kts`:

```kotlin
implementation(libs.micronaut.security.ldap)
```

- [ ] **Step 3: Create LDAP AuthenticationProvider**

Create `backend/src/main/java/backend/security/AuthenticationProviderLdap.java`:

```java
package backend.security;

import io.micronaut.http.HttpRequest;
import io.micronaut.security.authentication.AuthenticationFailureReason;
import io.micronaut.security.authentication.AuthenticationRequest;
import io.micronaut.security.authentication.AuthenticationResponse;
import io.micronaut.security.authentication.provider.HttpRequestAuthenticationProvider;
import io.micronaut.security.ldap.LdapAuthenticationProvider;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public class AuthenticationProviderLdap<T> implements HttpRequestAuthenticationProvider<T> {

    private static final Logger LOG = LoggerFactory.getLogger(AuthenticationProviderLdap.class);
    private final LdapAuthenticationProvider ldapAuthenticationProvider;

    public AuthenticationProviderLdap(LdapAuthenticationProvider ldapAuthenticationProvider) {
        this.ldapAuthenticationProvider = ldapAuthenticationProvider;
    }

    @Override
    public AuthenticationResponse authenticate(HttpRequest<T> requestContext,
            AuthenticationRequest<String, String> authenticationRequest) {
        try {
            AuthenticationResponse response = ldapAuthenticationProvider.authenticate(authenticationRequest);
            if (response.isAuthenticated()) {
                LOG.info("LDAP auth success for user: {}", authenticationRequest.getIdentity());
                return AuthenticationResponse.success(authenticationRequest.getIdentity(),
                        List.of("ROLE_LDAP"), Map.of("auth_provider", "ldap"));
            }
            return response;
        } catch (Exception e) {
            LOG.warn("LDAP auth failed for user {}: {}", authenticationRequest.getIdentity(), e.getMessage());
            return AuthenticationResponse.failure(AuthenticationFailureReason.CREDENTIALS_DO_NOT_MATCH);
        }
    }
}
```

- [ ] **Step 4: Create AuthController with LDAP login endpoint and provider info endpoint**

Create `backend/src/main/java/backend/controller/AuthController.java`:

```java
package backend.controller;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Get;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.authentication.AuthenticationRequest;
import io.micronaut.security.authentication.AuthenticationResponse;
import io.micronaut.security.authentication.Authenticator;
import io.micronaut.security.rules.SecurityRule;
import io.micronaut.security.token.generator.TokenGenerator;
import io.micronaut.security.token.render.BearerAccessRefreshToken;
import java.security.Principal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.reactivestreams.Publisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Secured(SecurityRule.IS_ANONYMOUS)
@Controller("/api/public/auth")
public class AuthController {

    private static final Logger LOG = LoggerFactory.getLogger(AuthController.class);
    private final Authenticator authenticator;
    private final TokenGenerator tokenGenerator;

    public AuthController(Authenticator authenticator, TokenGenerator tokenGenerator) {
        this.authenticator = authenticator;
        this.tokenGenerator = tokenGenerator;
    }

    @Get("/providers")
    public Map<String, Object> getProviders() {
        return Map.of(
            "local", Map.of("enabled", true, "label", "Username / Password"),
            "ldap", Map.of("enabled", true, "label", "AD / LDAP"),
            "saml", Map.of("enabled", true, "label", "SAML"),
            "oidc", Map.of("enabled", true, "label", "OpenID Connect")
        );
    }

    @Post("/login/ldap")
    public Publisher<HttpResponse<Map<String, Object>>> loginLdap(
            @Body Map<String, String> body,
            HttpRequest<?> request) {
        String username = body.get("username");
        String password = body.get("password");

        AuthenticationRequest<String, String> authRequest =
                new AuthenticationRequest<>() {
                    @Override
                    public String getIdentity() { return username; }
                    @Override
                    public String getSecret() { return password; }
                };

        return authenticator.authenticate(request, authRequest)
                .map(authResponse -> {
                    if (authResponse.isAuthenticated()) {
                        Map<String, Object> claims = Map.of(
                            "sub", authResponse.getAuthentication().get().getName(),
                            "roles", authResponse.getAuthentication().get().getRoles(),
                            "auth_provider", authResponse.getAuthentication().get()
                                .getAttributes().getOrDefault("auth_provider", "ldap")
                        );
                        Optional<String> token = tokenGenerator.generateToken(claims);
                        if (token.isPresent()) {
                            return HttpResponse.ok(Map.of(
                                "access_token", token.get(),
                                "token_type", "bearer"
                            ));
                        }
                        return HttpResponse.<Map<String, Object>>unauthorized()
                                .body(Map.of("error", "Token generation failed"));
                    }
                    return HttpResponse.<Map<String, Object>>unauthorized()
                            .body(Map.of("error", "Invalid credentials"));
                });
    }
}
```

- [ ] **Step 5: Add LDAP configuration to application.properties**

Append to `backend/src/main/resources/application.properties`:

```properties
# LDAP Configuration
# Configure these for your AD/LDAP server
micronaut.security.ldap.enabled=true
micronaut.security.ldap.context.server=ldap://localhost:389
micronaut.security.ldap.context.managerDn=cn=admin,dc=example,dc=com
micronaut.security.ldap.context.manager-password=admin
micronaut.security.ldap.search.base=dc=example,dc=com
micronaut.security.ldap.search.subtree=true
micronaut.security.ldap.groups.enabled=true
micronaut.security.ldap.groups.base=ou=Groups,dc=example,dc=com
```

- [ ] **Step 6: Verify build compiles**

```bash
cd backend && ./gradlew compileJava
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add backend/gradle/libs.versions.toml backend/build.gradle.kts backend/src/main/java/backend/security/AuthenticationProviderLdap.java backend/src/main/java/backend/controller/AuthController.java backend/src/main/resources/application.properties
git commit -m "feat: add LDAP authentication provider and /api/public/auth endpoints"
```

---

## Task 3: Backend — OIDC Authentication

**Files:**
- Modify: `backend/gradle/libs.versions.toml`
- Modify: `backend/build.gradle.kts`
- Modify: `backend/src/main/resources/application.properties`

- [ ] **Step 1: Add Micronaut Security OAuth2 dependency to version catalog**

Add to `backend/gradle/libs.versions.toml` under `[libraries]`:

```toml
micronaut-security-oauth2 = { group = "io.micronaut.security", name = "micronaut-security-oauth2" }
```

- [ ] **Step 2: Add dependency to build.gradle.kts**

Add to `dependencies { ... }` in `backend/build.gradle.kts`:

```kotlin
implementation(libs.micronaut.security.oauth2)
```

- [ ] **Step 3: Add OIDC configuration to application.properties**

Append to `backend/src/main/resources/application.properties`:

```properties
# OIDC Configuration
# Configure these for your OIDC provider (e.g., Keycloak, Okta, Azure AD)
micronaut.security.oauth2.enabled=true
micronaut.security.oauth2.clients.generic-oauth.openid.token.auth-method=client-secret-post
micronaut.security.oauth2.clients.generic-oauth.client-id=${OIDC_CLIENT_ID:my-client-id}
micronaut.security.oauth2.clients.generic-oauth.client-secret=${OIDC_CLIENT_SECRET:my-client-secret}
micronaut.security.oauth2.clients.generic-oauth.openid.issuer=${OIDC_ISSUER:https://your-oidc-provider.example.com/realms/master}
# Callback endpoint: GET /oauth/callback/generic-oauth
micronaut.security.oauth2.clients.generic-oauth.enabled=true
```

Micronaut's OAuth2 module automatically:
- Registers `/oauth/authorization/generic-oauth` for initiating the OIDC flow
- Registers `/oauth/callback/generic-oauth` for the callback
- Issues a JWT on successful OIDC authentication

The frontend just needs to redirect the user to `/oauth/authorization/generic-oauth`.

- [ ] **Step 4: Verify build compiles**

```bash
cd backend && ./gradlew compileJava
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add backend/gradle/libs.versions.toml backend/build.gradle.kts backend/src/main/resources/application.properties
git commit -m "feat: add OIDC authentication via Micronaut Security OAuth2"
```

---

## Task 4: Backend — SAML Authentication

Micronaut has no built-in SAML support. We implement SP-initiated SAML using a minimal custom controller. For production, replace this with a dedicated SAML library (pac4j, Shibboleth SP, or a reverse proxy like Apache mod_auth_mellon).

**Files:**
- Create: `backend/src/main/java/backend/controller/SamlController.java`
- Modify: `backend/src/main/resources/application.properties`

- [ ] **Step 1: Create SamlController with SP-initiated redirect and ACS callback**

Create `backend/src/main/java/backend/controller/SamlController.java`:

```java
package backend.controller;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.rules.SecurityRule;
import io.micronaut.security.token.generator.TokenGenerator;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Secured(SecurityRule.IS_ANONYMOUS)
@Controller("/api/public/auth/saml")
public class SamlController {

    private static final Logger LOG = LoggerFactory.getLogger(SamlController.class);
    private final TokenGenerator tokenGenerator;

    public SamlController(TokenGenerator tokenGenerator) {
        this.tokenGenerator = tokenGenerator;
    }

    @Get("/redirect")
    public HttpResponse<?> samlRedirect() {
        String idpSsoUrl = System.getProperty("saml.idp.sso.url",
                "https://your-idp.example.com/saml/sso");
        String spEntityId = System.getProperty("saml.sp.entity.id",
                "universal-login");
        String relayState = generateRelayState();

        String samlRequest = buildAuthnRequest(spEntityId);
        String encoded = Base64.getEncoder().encodeToString(
                samlRequest.getBytes(StandardCharsets.UTF_8));

        String redirectUrl = idpSsoUrl
                + "?SAMLRequest=" + urlEncode(encoded)
                + "&RelayState=" + urlEncode(relayState);

        LOG.info("SAML redirect to IdP: {}", idpSsoUrl);
        return HttpResponse.redirect(URI.create(redirectUrl));
    }

    @Post("/acs")
    public HttpResponse<?> assertionConsumerService(
            @QueryValue(value = "SAMLResponse", defaultValue = "") String samlResponse,
            @QueryValue(value = "RelayState", defaultValue = "") String relayState) {
        LOG.info("SAML ACS received");

        if (samlResponse == null || samlResponse.isBlank()) {
            return HttpResponse.badRequest(Map.of("error", "Missing SAMLResponse"));
        }

        String username = extractUsernameFromSamlResponse(samlResponse);

        if (username == null) {
            return HttpResponse.unauthorized()
                    .body(Map.of("error", "Failed to extract identity from SAML response"));
        }

        Map<String, Object> claims = Map.of(
                "sub", username,
                "roles", java.util.List.of("ROLE_SAML"),
                "auth_provider", "saml"
        );

        Optional<String> token = tokenGenerator.generateToken(claims);
        if (token.isPresent()) {
            return HttpResponse.ok(Map.of(
                    "access_token", token.get(),
                    "token_type", "bearer",
                    "username", username
            ));
        }

        return HttpResponse.serverError(Map.of("error", "Token generation failed"));
    }

    private String buildAuthnRequest(String spEntityId) {
        String id = "_" + generateRelayState();
        return "<samlp:AuthnRequest xmlns:samlp=\"urn:oasis:names:tc:SAML:2.0:protocol\" "
                + "xmlns:saml=\"urn:oasis:names:tc:SAML:2.0:assertion\" "
                + "ID=\"" + id + "\" "
                + "Version=\"2.0\" "
                + "IssueInstant=\"" + java.time.Instant.now().toString() + "\" "
                + "AssertionConsumerServiceURL=\"http://localhost:8080/api/public/auth/saml/acs\" "
                + "Destination=\"https://your-idp.example.com/saml/sso\">"
                + "<saml:Issuer>" + spEntityId + "</saml:Issuer>"
                + "</samlp:AuthnRequest>";
    }

    private String extractUsernameFromSamlResponse(String samlResponse) {
        try {
            String decoded = new String(Base64.getDecoder().decode(samlResponse),
                    StandardCharsets.UTF_8);
            LOG.debug("SAML Response (decoded, first 500 chars): {}",
                    decoded.substring(0, Math.min(decoded.length(), 500)));

            int nameIdStart = decoded.indexOf("<NameID>");
            int nameIdEnd = decoded.indexOf("</NameID>");
            if (nameIdStart >= 0 && nameIdEnd > nameIdStart) {
                return decoded.substring(nameIdStart + 8, nameIdEnd).trim();
            }

            int attrStart = decoded.indexOf("NameIdentifier");
            if (attrStart >= 0) {
                int valueStart = decoded.indexOf(">", attrStart) + 1;
                int valueEnd = decoded.indexOf("<", valueStart);
                if (valueEnd > valueStart) {
                    return decoded.substring(valueStart, valueEnd).trim();
                }
            }

            LOG.warn("Could not extract username from SAML response");
            return null;
        } catch (Exception e) {
            LOG.error("Failed to parse SAML response", e);
            return null;
        }
    }

    private String generateRelayState() {
        SecureRandom random = new SecureRandom();
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String urlEncode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
```

- [ ] **Step 2: Add SAML configuration properties to application.properties**

Append to `backend/src/main/resources/application.properties`:

```properties
# SAML Configuration
# Set these via system properties or environment variables for your IdP
# -D saml.idp.sso.url=https://your-idp.example.com/saml/sso
# -D saml.sp.entity.id=universal-login
# -D saml.sp.acs.url=http://localhost:8080/api/public/auth/saml/acs
```

- [ ] **Step 3: Verify build compiles**

```bash
cd backend && ./gradlew compileJava
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add backend/src/main/java/backend/controller/SamlController.java backend/src/main/resources/application.properties
git commit -m "feat: add SAML SP-initiated SSO controller"
```

---

## Task 5: Frontend — Multi-Auth Login Page

**Files:**
- Modify: `frontend/src/routes/public/login.tsx`
- Modify: `frontend/src/utils/api.ts`

- [ ] **Step 1: Add LDAP login and provider helpers to api.ts**

Replace the entire contents of `frontend/src/utils/api.ts` with:

```typescript
export const API_BASE = "";

export interface ApiResponse<T = any> {
  success: boolean;
  data?: T;
  error?: string;
}

export async function fetchWithAuth(
  url: string,
  options: RequestInit = {}
): Promise<Response> {
  const token = localStorage.getItem("token");
  const headers = new Headers(options.headers || {});
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }
  return fetch(`${API_BASE}${url}`, { ...options, headers });
}

export async function validateToken(): Promise<boolean> {
  try {
    const response = await fetchWithAuth("/api/protected/home");
    if (response.status === 401) {
      localStorage.removeItem("token");
      return false;
    }
    return response.ok;
  } catch (error) {
    console.error("Token validation error:", error);
    return false;
  }
}

export async function login(
  username: string,
  password: string
): Promise<ApiResponse<{ access_token: string }>> {
  try {
    const response = await fetch("/api/public/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username, password }),
    });
    if (response.ok) {
      const data = await response.json();
      return { success: true, data };
    }
    return {
      success: false,
      error: response.status === 401 ? "Invalid username or password" : "Login failed",
    };
  } catch (error) {
    return { success: false, error: "Network error. Please check your connection." };
  }
}

export async function loginLdap(
  username: string,
  password: string
): Promise<ApiResponse<{ access_token: string }>> {
  try {
    const response = await fetch("/api/public/auth/login/ldap", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username, password }),
    });
    if (response.ok) {
      const data = await response.json();
      return { success: true, data };
    }
    return {
      success: false,
      error: response.status === 401 ? "Invalid LDAP credentials" : "LDAP login failed",
    };
  } catch (error) {
    return { success: false, error: "Network error. Please check your connection." };
  }
}

export function getOidcRedirectUrl(): string {
  return "/oauth/authorization/generic-oauth";
}

export function getSamlRedirectUrl(): string {
  return "/api/public/auth/saml/redirect";
}

export type AuthProvider = "local" | "ldap" | "saml" | "oidc";
```

- [ ] **Step 2: Rewrite login page with 4 auth method tabs**

Replace the entire contents of `frontend/src/routes/public/login.tsx` with:

```tsx
import { createSignal } from "solid-js";
import { useNavigate, A } from "@solidjs/router";
import { login, loginLdap, getOidcRedirectUrl, getSamlRedirectUrl } from "../../utils/api";
import type { AuthProvider } from "../../utils/api";

const TABS: { key: AuthProvider; label: string }[] = [
  { key: "local", label: "Username / Password" },
  { key: "ldap", label: "AD / LDAP" },
  { key: "saml", label: "SAML" },
  { key: "oidc", label: "OpenID Connect" },
];

export default function Login() {
  const [tab, setTab] = createSignal<AuthProvider>("local");
  const [username, setUsername] = createSignal("");
  const [password, setPassword] = createSignal("");
  const [error, setError] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const navigate = useNavigate();

  const handleLocalLogin = async (e: Event) => {
    e.preventDefault();
    setError("");
    setLoading(true);
    const result = await login(username(), password());
    setLoading(false);
    if (result.success && result.data?.access_token) {
      localStorage.setItem("token", result.data.access_token);
      navigate("/protected");
    } else {
      setError(result.error || "Login failed.");
    }
  };

  const handleLdapLogin = async (e: Event) => {
    e.preventDefault();
    setError("");
    setLoading(true);
    const result = await loginLdap(username(), password());
    setLoading(false);
    if (result.success && result.data?.access_token) {
      localStorage.setItem("token", result.data.access_token);
      navigate("/protected");
    } else {
      setError(result.error || "LDAP login failed.");
    }
  };

  const handleSamlRedirect = () => {
    window.location.href = getSamlRedirectUrl();
  };

  const handleOidcRedirect = () => {
    window.location.href = getOidcRedirectUrl();
  };

  return (
    <main style={{ padding: "2rem", "max-width": "480px", margin: "0 auto" }}>
      <h1>Sign In</h1>

      <div style={{ display: "flex", "border-bottom": "1px solid #ccc", "margin-bottom": "1rem" }}>
        {TABS.map((t) => (
          <button
            onClick={() => { setTab(t.key); setError(""); }}
            style={{
              padding: "0.5rem 1rem",
              border: "none",
              background: tab() === t.key ? "#eee" : "transparent",
              "border-bottom": tab() === t.key ? "2px solid #333" : "2px solid transparent",
              cursor: "pointer",
              "font-size": "0.85rem",
            }}
          >
            {t.label}
          </button>
        ))}
      </div>

      {error() && (
        <p style={{ color: "red", background: "#fee", padding: "10px" }}>{error()}</p>
      )}

      {tab() === "local" && (
        <form onSubmit={handleLocalLogin} style={{ display: "flex", "flex-direction": "column", gap: "10px" }}>
          <label>
            Username<br />
            <input
              type="text"
              value={username()}
              onInput={(e) => setUsername(e.currentTarget.value)}
              style={{ width: "100%", padding: "0.4rem" }}
            />
          </label>
          <label>
            Password<br />
            <input
              type="password"
              value={password()}
              onInput={(e) => setPassword(e.currentTarget.value)}
              style={{ width: "100%", padding: "0.4rem" }}
            />
          </label>
          <button type="submit" disabled={loading()} style={{ padding: "0.5rem" }}>
            {loading() ? "Signing in..." : "Sign In"}
          </button>
        </form>
      )}

      {tab() === "ldap" && (
        <form onSubmit={handleLdapLogin} style={{ display: "flex", "flex-direction": "column", gap: "10px" }}>
          <p style={{ "font-size": "0.85rem", color: "#666" }}>
            Authenticate using your corporate AD / LDAP credentials.
          </p>
          <label>
            Username<br />
            <input
              type="text"
              value={username()}
              onInput={(e) => setUsername(e.currentTarget.value)}
              style={{ width: "100%", padding: "0.4rem" }}
            />
          </label>
          <label>
            Password<br />
            <input
              type="password"
              value={password()}
              onInput={(e) => setPassword(e.currentTarget.value)}
              style={{ width: "100%", padding: "0.4rem" }}
            />
          </label>
          <button type="submit" disabled={loading()} style={{ padding: "0.5rem" }}>
            {loading() ? "Signing in..." : "Sign In with LDAP"}
          </button>
        </form>
      )}

      {tab() === "saml" && (
        <div style={{ display: "flex", "flex-direction": "column", gap: "10px" }}>
          <p style={{ "font-size": "0.85rem", color: "#666" }}>
            You will be redirected to your organization's SAML identity provider.
          </p>
          <button
            onClick={handleSamlRedirect}
            style={{ padding: "0.5rem" }}
          >
            Sign In with SAML
          </button>
        </div>
      )}

      {tab() === "oidc" && (
        <div style={{ display: "flex", "flex-direction": "column", gap: "10px" }}>
          <p style={{ "font-size": "0.85rem", color: "#666" }}>
            You will be redirected to your OpenID Connect provider for authentication.
          </p>
          <button
            onClick={handleOidcRedirect}
            style={{ padding: "0.5rem" }}
          >
            Sign In with OpenID Connect
          </button>
        </div>
      )}

      <br />
      <A href="/">Back to Home</A>
    </main>
  );
}
```

- [ ] **Step 3: Verify frontend builds**

```bash
cd frontend && bun run build
```

Expected: Build succeeds with no errors.

- [ ] **Step 4: Commit**

```bash
git add frontend/src/routes/public/login.tsx frontend/src/utils/api.ts
git commit -m "feat: multi-auth login page with local, LDAP, SAML, OIDC tabs"
```

---

## Task 6: Integration Verification

- [ ] **Step 1: Delete old H2 database**

```bash
rm -f backend/.temp/universallogin.mv.db backend/.temp/universallogin.trace.db
```

- [ ] **Step 2: Build full project**

```bash
cd backend && ./gradlew compileJava
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Start backend and verify providers endpoint**

```bash
cd backend && ./gradlew run &
sleep 10
curl -s http://localhost:8080/api/public/auth/providers | python3 -m json.tool
```

Expected:
```json
{
  "local": { "enabled": true, "label": "Username / Password" },
  "ldap": { "enabled": true, "label": "AD / LDAP" },
  "saml": { "enabled": true, "label": "SAML" },
  "oidc": { "enabled": true, "label": "OpenID Connect" }
}
```

- [ ] **Step 4: Verify local login still works**

```bash
curl -s http://localhost:8080/api/public/login \
  -X POST -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin"}'
```

Expected: JSON with `access_token`.

- [ ] **Step 5: Start frontend dev server and visually verify login page**

```bash
cd frontend && bun run dev &
```

Open `http://localhost:3000/ui/public/login` — verify:
- 4 tabs visible: Username/Password, AD/LDAP, SAML, OpenID Connect
- Local tab: form with username/password, login works
- LDAP tab: form with username/password
- SAML tab: single "Sign In with SAML" button
- OIDC tab: single "Sign In with OpenID Connect" button

- [ ] **Step 6: Kill running servers**

```bash
kill %1 %2 2>/dev/null; true
```

- [ ] **Step 7: Commit any remaining fixes**

Only if changes were needed during verification.

---

## Notes for Production Use

| Provider | What to configure |
|----------|-------------------|
| **LDAP** | Set `micronaut.security.ldap.context.server`, `managerDn`, `manager-password`, `search.base`, `groups.base` to point to your AD/LDAP server |
| **OIDC** | Set env vars `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET`, `OIDC_ISSUER` to your IdP (Keycloak, Okta, Azure AD, etc.) |
| **SAML** | Set system properties `saml.idp.sso.url`, `saml.sp.entity.id`, `saml.sp.acs.url`. For production, replace `SamlController` with a proper SAML library (pac4j-saml, Shibboleth) that handles signature verification |
