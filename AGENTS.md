# AI Agents Documentation

This document provides context and guidelines for AI agents working on the **Universal Login** project.

## Project Overview

A universal login system with a SolidStart SPA frontend served by a Micronaut backend. The frontend builds to static assets embedded in the backend JAR. Authentication uses JWT bearer tokens. The project is preparing to support multiple auth mechanisms (local, LDAP, SAML, OIDC).

## Architecture

### Frontend (SolidStart + Vinxi)
- **Build tool:** `bun` (never npm)
- **Config:** `frontend/app.config.ts` — CSR-only (`ssr: false`), static preset, `baseURL: "/ui"`
- **Router:** SolidStart file-based routing with `<Router base="/ui">` in `app.tsx`
- **Routes:** `index.tsx` (home), `public/` (public pages), `protected/` (auth-required pages)
- **Auth utils:** `frontend/src/utils/api.ts` — `login()`, `loginLdap()`, `validateToken()`, `fetchWithAuth()`, `getSamlRedirectUrl()`, `getOidcRedirectUrl()`
- **Dev API base:** In dev mode, API calls proxy to `http://localhost:8080` via `API_BASE` in `api.ts`

### Backend (Micronaut + Gradle)
- **Java 25**, Micronaut 4.6.2, Netty runtime
- **Security:** JWT bearer tokens via `micronaut-security-jwt`, LDAP via `micronaut-security-ldap`, OIDC via `micronaut-security-oauth2`
- **Database:** H2 file-based at `.temp/universallogin` with `AUTO_SERVER=TRUE`
- **Migrations:** Flyway — all schema changes must go through `src/main/resources/db/migration/`
- **Auth providers:** `AuthenticationProviderUserPassword` (local), auto-configured LDAP provider
- **SAML:** Custom `SamlController` (SP-initiated redirect + ACS callback)
- **Static serving:** Frontend built assets served at `/ui/**` via `SpaController` (SPA fallback to `classpath:public/index.html`)
- **Build integration:** `build.gradle.kts` has `copyFrontend` task that runs `bun run build` and copies `.output/public/` into the backend JAR

### API Endpoints
| Endpoint | Method | Auth | Purpose |
|----------|--------|------|---------|
| `/` | GET | Anonymous | Redirects to `/ui/` |
| `/ui/{path}` | GET | Anonymous | Serves SPA (classpath:public/index.html fallback) |
| `/api/public/login` | POST | Anonymous | Local username/password login, returns JWT |
| `/api/public/auth/providers` | GET | Anonymous | Returns available auth providers and status (dynamic) |
| `/api/public/auth/login/ldap` | POST | Anonymous | LDAP / Windows AD login, returns JWT |
| `/api/public/auth/saml/generic/redirect` | GET | Anonymous | Initiates SAML SP-initiated SSO |
| `/api/public/auth/saml/generic/acs` | POST | Anonymous | SAML ACS callback |
| `/api/public/auth/saml/entra-id/redirect` | GET | Anonymous | Initiates Microsoft Entra ID SAML SSO |
| `/api/public/auth/saml/entra-id/acs` | POST | Anonymous | Entra ID SAML ACS callback |
| `/oauth/authorization/generic-oauth` | GET | Anonymous | Initiates generic OIDC flow |
| `/oauth/authorization/entra-id-oidc` | GET | Anonymous | Initiates Microsoft Entra ID OIDC flow |
| `/oauth/authorization/github` | GET | Anonymous | Initiates GitHub OIDC flow |
| `/oauth/authorization/gitlab` | GET | Anonymous | Initiates GitLab OIDC flow |
| `/api/protected/home` | GET | Authenticated | Returns `{ "username": "..." }` |

### Frontend Routes (under `/ui/`)
| Route | Description |
|-------|-------------|
| `/` | Home page with links |
| `/public` | Public landing page |
| `/public/login` | Dynamic multi-auth login (9 providers, only enabled shown) |
| `/protected` | Protected page with token validation |

### Dev Users
| Username | Password | Notes |
|----------|----------|-------|
| admin | admin | Seeded by `DataInitializer` |
| auditor | auditor | |
| manager | manager | |
| staff | staff | |

## Commands

```bash
# Frontend dev server (port 3000)
cd frontend && bun run dev

# Frontend production build
cd frontend && bun run build

# Backend (builds frontend first, runs on port 8080)
cd backend && ./gradlew run

# Backend compile only
cd backend && ./gradlew compileJava

# Delete H2 database (forces Flyway re-run)
rm -f backend/.temp/universallogin.mv.db backend/.temp/universallogin.trace.db
```

## Conventions

- **Dependencies:** Always use the Gradle Version Catalog in `backend/gradle/libs.versions.toml`. Never hardcode versions in `build.gradle.kts`.
- **Frontend package manager:** Always use `bun`. Never use `npm`.
- **Database changes:** Always via Flyway migration files. Never modify schema directly.
- **New seed users:** Add to `DataInitializer.java` in the `backend.data` package.
- **Code style:** No comments unless explicitly requested.

## Known Constraints

- **Java 25** — ensure your runtime supports this
- **CORS** — configured for `http://localhost:3000`. Update `application.properties` if the frontend dev port changes.
- **JWT secret** — default is `pleaseChangeThisSecretToSomethingRobustAndKeepItSecret`. Override with env var `JWT_GENERATOR_SIGNATURE_SECRET`.
- **Provider toggle env vars** — set to `true` to enable: `LDAP_ENABLED`, `AD_ENABLED`, `SAML_ENABLED`, `ENTRA_SAML_ENABLED`, `OIDC_ENABLED`, `ENTRA_OIDC_ENABLED`, `GITHUB_OIDC_ENABLED`, `GITLAB_OIDC_ENABLED`. All default to `false` except local.
- **Dev server `/` redirect** — the Vinxi dev server (port 3000) returns 503 for `/` because no route handles it when `baseURL: "/ui"`. The backend (port 8080) correctly redirects `/` to `/ui/` via `SpaController`. Dev users should navigate to `localhost:3000/ui/` directly.

---

*Last Updated: 2026-04-29*
