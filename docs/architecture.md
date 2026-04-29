# Architecture

## System Overview

Universal Login is a monolithic application where a Micronaut backend serves both the API and the embedded SolidStart SPA frontend. The frontend builds to static assets that are packaged into the backend JAR.

```
┌─────────────────────────────────────────────────┐
│                  Browser                         │
│                                                  │
│  /ui/**  ──────►  SolidStart SPA (CSR)           │
│  /api/** ──────►  REST API calls                 │
└──────────────────────┬──────────────────────────┘
                       │ HTTP
┌──────────────────────▼──────────────────────────┐
│              Micronaut (Netty)                    │
│                   Port 8080                       │
│                                                   │
│  ┌─────────────┐  ┌──────────────┐  ┌─────────┐ │
│  │ SpaController│  │ Auth Endpoints│  │Protected │ │
│  │  /ui/**      │  │ /api/public/* │  │/api/pro-*│ │
│  │  / → /ui/    │  │               │  │          │ │
│  └──────┬───────┘  └───────┬───────┘  └────┬─────┘ │
│         │                  │                │       │
│  ┌──────▼───────┐  ┌───────▼───────┐  ┌────▼─────┐ │
│  │  Static      │  │ Auth Providers│  │ JWT      │ │
│  │  Resources   │  │               │  │ Validator│ │
│  │  (classpath) │  │ • Local       │  │          │ │
│  └──────────────┘  │ • LDAP        │  └──────────┘ │
│                     │ • SAML        │               │
│                     │ • OIDC        │               │
│                     └───────┬───────┘               │
│                             │                       │
│  ┌──────────────────────────▼────────────────────┐ │
│  │              JWT Token Generator               │ │
│  │        (signs with configurable secret)        │ │
│  └───────────────────────────────────────────────┘ │
│                                                    │
│  ┌───────────────────────────────────────────────┐ │
│  │           H2 Database + Flyway                │ │
│  │          .temp/universallogin                  │ │
│  └───────────────────────────────────────────────┘ │
└────────────────────────────────────────────────────┘
```

## Key Design Decisions

### ADR-01: CSR-Only Frontend

**Decision:** Use client-side rendering only (`ssr: false` in SolidStart config).

**Rationale:** The SPA is served as static assets from the Micronaut backend. Server-side rendering would require a Node.js runtime alongside Micronaut, adding deployment complexity. CSR with JWT auth is sufficient for this use case.

**Consequences:**
- No SEO (not needed for an auth portal)
- Simpler deployment (static files only)
- No hydration mismatch bugs

### ADR-02: Frontend Embedded in Backend JAR

**Decision:** Build the frontend during the Gradle `processResources` phase and include it in the backend JAR.

**Rationale:** Single deployment artifact. No need for a separate web server or CDN for the frontend. The `copyFrontend` Gradle task runs `bun run build` and copies `.output/public/` into the classpath.

**Consequences:**
- One JAR to deploy
- Frontend changes require backend rebuild
- `./gradlew run` is the single command for everything

### ADR-03: JWT Bearer Tokens

**Decision:** Use JWT for stateless authentication via Micronaut Security's `micronaut-security-jwt`.

**Rationale:** Stateless tokens work well with SPA frontends. No server-side session store needed. Micronaut handles token generation, validation, and endpoint protection via annotations.

**Consequences:**
- Tokens contain all auth info (no session lookup)
- Token revocation requires additional infrastructure (not implemented)
- All auth providers must issue the same JWT format

### ADR-04: Base Path `/ui` for Frontend

**Decision:** Serve the SPA under `/ui/` path prefix with `baseURL: "/ui"` in SolidStart config.

**Rationale:** Avoids collision between frontend routes and API routes (`/api/**`). Clean separation allows the backend to handle `/api/**` with Micronaut controllers and `/ui/**` with static file serving.

**Consequences:**
- `<Router base="/ui">` in app.tsx
- All frontend links/routes are relative to `/ui/`
- Dev server requires navigating to `localhost:3000/ui/` directly

### ADR-05: Flyway for Schema Management

**Decision:** All database schema changes go through Flyway migration files.

**Rationale:** Version-controlled, repeatable schema changes. Flyway runs automatically on startup, applying pending migrations. Eliminates manual schema management.

**Consequences:**
- Never modify schema directly
- Migrations are one-way (no built-in rollback)
- Delete `.temp/` H2 files to force fresh migration

### ADR-06: SAML via Custom Controller

**Decision:** Implement SAML SP-initiated SSO with a custom controller rather than a full SAML library.

**Rationale:** Micronaut has no built-in SAML support. Full SAML libraries (OpenSAML, pac4j-saml) are complex and heavy. For initial implementation, a minimal controller handling redirect and response parsing is sufficient.

**Consequences:**
- No XML signature verification (not production-safe)
- Must be replaced with a proper SAML library for production
- Works for testing with SAML test tools

## Authentication Flows

### Local (Username/Password)

```
Browser                     Backend
  │                           │
  │  POST /api/public/login   │
  │  { username, password }   │
  │ ─────────────────────────►│
  │                           │ AuthenticationProviderUserPassword
  │                           │ looks up user in H2 database
  │                           │
  │  { access_token: "jwt" }  │
  │ ◄─────────────────────────│
  │                           │
  │  GET /api/protected/home  │
  │  Authorization: Bearer jwt│
  │ ─────────────────────────►│
  │                           │ JWT validation
  │  { username: "admin" }    │
  │ ◄─────────────────────────│
```

### LDAP

```
Browser                     Backend                  LDAP Server
  │                           │                        │
  │  POST /api/public/auth/login/ldap                  │
  │  { username, password }   │                        │
  │ ─────────────────────────►│                        │
  │                           │  Bind with credentials │
  │                           │ ──────────────────────►│
  │                           │  Search for groups      │
  │                           │ ──────────────────────►│
  │                           │                        │
  │  { access_token: "jwt" }  │                        │
  │ ◄─────────────────────────│                        │
```

### OIDC

```
Browser          Backend        OIDC Provider
  │                │                │
  │  Click "Sign In with OIDC"     │
  │ ──────────────►│                │
  │  302 redirect  │                │
  │ ◄──────────────│                │
  │                               │
  │  GET /oauth/authorization/    │
  │       generic-oauth           │
  │ ─────────────────────────────►│
  │                               │
  │  User authenticates           │
  │                               │
  │  302 to /oauth/callback/      │
  │       generic-oauth?code=xxx  │
  │ ◄────────────────────────────│
  │                │               │
  │ ──────────────►│               │
  │                │  Exchange code │
  │                │  for tokens    │
  │                │ ──────────────►│
  │                │               │
  │  Set JWT cookie / redirect    │
  │ ◄──────────────│               │
```

### SAML

```
Browser          Backend        SAML IdP
  │                │                │
  │  Click "Sign In with SAML"     │
  │ ──────────────►│                │
  │                │                │
  │  302 to IdP with SAMLRequest   │
  │ ◄──────────────│                │
  │                               │
  │  GET IdP SSO URL              │
  │ ─────────────────────────────►│
  │                               │
  │  User authenticates           │
  │                               │
  │  POST /api/public/auth/       │
  │       saml/acs                │
  │  SAMLResponse=...             │
  │ ◄────────────────────────────│
  │                │               │
  │ ──────────────►│               │
  │                │ Parse response │
  │                │ Extract NameID │
  │                │ Issue JWT      │
  │                               │
  │  { access_token: "jwt" }      │
  │ ◄──────────────│               │
```

## Data Model

### `users` Table

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | BIGINT | PK, AUTO_INCREMENT | Internal ID |
| `username` | VARCHAR(255) | NOT NULL, UNIQUE | Login identifier |
| `password` | VARCHAR(255) | NOT NULL | Plaintext (dev only) |
| `auth_provider` | VARCHAR(50) | NOT NULL, DEFAULT 'local' | Auth mechanism: local, ldap, saml, oidc |

### JWT Claims

| Claim | Value | Description |
|-------|-------|-------------|
| `sub` | username | Subject identifier |
| `roles` | string[] | Assigned roles (e.g., ROLE_LDAP, ROLE_SAML) |
| `auth_provider` | string | Which auth method was used |
| `iat` | timestamp | Issued at |
| `exp` | timestamp | Expiration |

## Security Configuration

### URL Access Rules

| Pattern | Access | Purpose |
|---------|--------|---------|
| `/api/public/**` | Anonymous | Login endpoints |
| `/api/protected/**` | Authenticated | Secured resources |
| `/ui/**` | Anonymous | Static SPA assets |
| `/**` | Anonymous | Root redirect |

### CORS

Configured for `http://localhost:3000` (frontend dev server). Must be updated if the dev port changes.
