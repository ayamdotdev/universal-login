# Universal Login

A multi-protocol authentication gateway with a SolidStart SPA frontend embedded in a Micronaut backend.

## Architecture

```
Browser → Micronaut (port 8080)
            ├── /api/public/**    → Auth endpoints (anonymous)
            ├── /api/protected/** → Secured endpoints (JWT)
            └── /ui/**            → SolidStart SPA (static assets)
```

The frontend builds to static assets (via `bun run build`) that are copied into the backend JAR. In production, Micronaut serves everything on a single port. During development, the Vinxi dev server runs separately on port 3000.

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Backend | Micronaut 4.6.2, Java 25, Netty |
| Frontend | SolidStart 1.3.2, SolidJS, Vinxi |
| Auth | JWT bearer tokens (Micronaut Security) |
| Database | H2 file-based, Micronaut Data JDBC |
| Migrations | Flyway |
| Build | Gradle (backend), Bun (frontend) |

## Quick Start

### Production (single server on port 8080)

```bash
cd backend && ./gradlew run
```

Opens `http://localhost:8080` → redirects to `/ui/`.

### Development (separate servers)

```bash
# Terminal 1: Backend (port 8080)
cd backend && ./gradlew run

# Terminal 2: Frontend dev server (port 3000)
cd frontend && bun run dev
```

Navigate to `http://localhost:3000/ui/` (the Vinxi dev server does not handle `/` when `baseURL: "/ui"`).

### Dev Users

| Username | Password |
|----------|----------|
| admin | admin |
| auditor | auditor |
| manager | manager |
| staff | staff |

## Project Structure

```
.
├── backend/                  # Micronaut application
│   ├── src/main/java/backend/
│   │   ├── controller/       # HTTP controllers
│   │   ├── domain/           # JPA entities
│   │   ├── repository/       # Data repositories
│   │   ├── security/         # Auth providers
│   │   └── data/             # Seed data
│   ├── src/main/resources/
│   │   ├── application.properties
│   │   └── db/migration/     # Flyway migrations
│   └── build.gradle.kts
├── frontend/                 # SolidStart SPA
│   ├── src/
│   │   ├── routes/           # File-based routing
│   │   ├── utils/            # API helpers
│   │   └── app.tsx           # Root app component
│   ├── app.config.ts
│   └── package.json
├── docs/                     # Documentation
│   ├── requirements.md
│   ├── architecture.md
│   └── api-reference.md
└── AGENTS.md                 # AI agent context
```

## Documentation

- [Requirements](docs/requirements.md)
- [Architecture](docs/architecture.md)
- [API Reference](docs/api-reference.md)
- [Multi-Auth Implementation Plan](docs/superpowers/plans/2026-04-29-multi-auth-login.md)

## Environment Variables

| Variable | Default | Purpose |
|----------|---------|---------|
| `JWT_GENERATOR_SIGNATURE_SECRET` | `pleaseChangeThisSecretToSomethingRobustAndKeepItSecret` | JWT signing key |
| `LDAP_ENABLED` | `false` | Enable generic LDAP |
| `AD_ENABLED` | `false` | Enable Windows Active Directory |
| `SAML_ENABLED` | `false` | Enable generic SAML |
| `ENTRA_SAML_ENABLED` | `false` | Enable Microsoft Entra ID SAML |
| `OIDC_ENABLED` | `false` | Enable generic OIDC |
| `ENTRA_OIDC_ENABLED` | `false` | Enable Microsoft Entra ID OIDC |
| `GITHUB_OIDC_ENABLED` | `false` | Enable GitHub OIDC |
| `GITLAB_OIDC_ENABLED` | `false` | Enable GitLab OIDC |

## Reset Database

```bash
rm -f backend/.temp/universallogin.mv.db backend/.temp/universallogin.trace.db
```
