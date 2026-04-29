# Requirements

## Overview

Universal Login is a multi-protocol authentication gateway that provides a single sign-in page supporting multiple authentication mechanisms. Users authenticate once and receive a JWT that grants access to protected resources.

## Functional Requirements

### FR-01: Authentication Methods

The system MUST support four authentication mechanisms:

| ID | Method | Flow Type | Status |
|----|--------|-----------|--------|
| FR-01.1 | Local username/password | Form POST | Implemented |
| FR-01.2 | AD/LDAP | Form POST (backend binds to LDAP) | Planned |
| FR-01.3 | SAML 2.0 | SP-initiated redirect | Planned |
| FR-01.4 | OpenID Connect | Authorization code redirect | Planned |

### FR-02: Login Page

- FR-02.1: The system MUST present a single login page with selectable auth methods.
- FR-02.2: Each auth method MUST be presented as a distinct tab or section.
- FR-02.3: Local and LDAP MUST present username/password form fields.
- FR-02.4: SAML and OIDC MUST present a single redirect button.
- FR-02.5: Failed authentication MUST display an error message.
- FR-02.6: The login page MUST be accessible without authentication.

### FR-03: Token Issuance

- FR-03.1: All auth methods MUST issue the same JWT format upon success.
- FR-03.2: The JWT MUST contain the username as `sub`, assigned roles, and the auth provider used.
- FR-03.3: The JWT MUST be signed with a configurable secret (`JWT_GENERATOR_SIGNATURE_SECRET` env var).
- FR-03.4: The token MUST be sent to the client as `access_token` in a JSON response.

### FR-04: Token Validation

- FR-04.1: Protected endpoints MUST require a valid JWT in the `Authorization: Bearer <token>` header.
- FR-04.2: Expired or invalid tokens MUST return HTTP 401.
- FR-04.3: The frontend MUST validate tokens on mount of protected routes by calling a backend endpoint.

### FR-05: Frontend Routing

- FR-05.1: The SPA MUST be served at `/ui/` path prefix.
- FR-05.2: All frontend routes MUST work with client-side routing (SPA fallback).
- FR-05.3: The root path `/` MUST redirect to `/ui/` in production (backend-served).
- FR-05.4: The frontend MUST use CSR-only rendering (no SSR/hydration).

### FR-06: Static Asset Serving

- FR-06.1: The backend MUST serve the built frontend as static assets from classpath.
- FR-06.2: The backend MUST fallback to `index.html` for any unmatched path under `/ui/` (SPA routing).
- FR-06.3: The frontend build MUST be integrated into the Gradle build process.

### FR-07: User Management (Dev)

- FR-07.1: The system MUST seed default users on startup if they don't exist.
- FR-07.2: Default users: admin, auditor, manager, staff (matching username/password).
- FR-07.3: Each user MUST track which auth provider they were created with.

### FR-08: Auth Provider Configuration

- FR-08.1: LDAP connection parameters MUST be configurable via application properties.
- FR-08.2: OIDC client ID, secret, and issuer MUST be configurable via environment variables.
- FR-08.3: SAML IdP SSO URL and SP entity ID MUST be configurable via system properties.
- FR-08.4: The system MUST expose an endpoint listing available auth providers and their status.

## Non-Functional Requirements

### NFR-01: Security

- NFR-01.1: Passwords MUST be stored securely (currently plaintext for dev — production requires hashing).
- NFR-01.2: JWT secret MUST NOT be committed to version control in production.
- NFR-01.3: CORS MUST be restricted to known origins.
- NFR-01.4: Security rules MUST explicitly define access for each URL pattern.

### NFR-02: Development Experience

- NFR-02.1: Frontend MUST use `bun` as package manager.
- NFR-02.2: Backend MUST use Gradle version catalog for all dependency versions.
- NFR-02.3: Database schema changes MUST go through Flyway migrations.
- NFR-02.4: The system MUST support hot-reload during frontend development.
- NFR-02.5: One command (`./gradlew run`) MUST build and run the entire application.

### NFR-03: Compatibility

- NFR-03.1: Java 25 runtime required.
- NFR-03.2: Node >= 22 required for frontend tooling.
- NFR-03.3: H2 database for development (production should use PostgreSQL/MySQL).

## Out of Scope

- User registration / self-service password reset
- Multi-factor authentication (MFA)
- Session management beyond JWT
- Role-based access control (RBAC) UI
- User administration UI
- Rate limiting
- Audit logging
- Password hashing (dev-only; required for production)
