# Backend — Micronaut Application

Java 25 backend serving the Universal Login API and embedded SPA.

## Commands

```bash
# Run (builds frontend first, port 8080)
./gradlew run

# Compile only (no frontend build)
./gradlew compileJava

# Run tests
./gradlew test

# Build JAR
./gradlew build
```

## Dependencies

All versions managed in `gradle/libs.versions.toml`. Key dependencies:

| Library | Purpose |
|---------|---------|
| `micronaut-security-jwt` | JWT authentication |
| `micronaut-data-jdbc` | Database access |
| `micronaut-flyway` | Schema migrations |
| `micronaut-jdbc-hikari` | Connection pooling |
| `h2` | Embedded database |

## Source Layout

```
src/main/java/backend/
├── Application.java              # Main class
├── controller/
│   ├── SpaController.java        # Serves SPA at /ui/**, redirects / to /ui/
│   ├── HomeController.java       # /api/protected/home — returns username
│   ├── AuthController.java       # /api/public/auth — LDAP login, provider info
│   └── SamlController.java       # /api/public/auth/saml — SAML redirect + ACS
├── domain/
│   └── User.java                 # User entity (id, username, password, authProvider)
├── repository/
│   └── UserRepository.java       # CRUD + findByUsername
├── security/
│   ├── AuthenticationProviderUserPassword.java  # Local username/password
│   └── AuthenticationProviderLdap.java          # LDAP/AD
└── data/
    └── DataInitializer.java      # Seeds dev users on startup
```

## Configuration

All config in `src/main/resources/application.properties`:

- **Database:** H2 file at `.temp/universallogin` with `AUTO_SERVER=TRUE`
- **Security:** JWT bearer tokens, login at `/api/public/login`
- **URL rules:** `/api/public/**` anonymous, `/api/protected/**` authenticated, `/ui/**` anonymous
- **CORS:** Allowed from `http://localhost:3000` (frontend dev server)

## Migrations

Flyway migrations in `src/main/resources/db/migration/`. Never modify schema directly.

| File | Description |
|------|-------------|
| `V1__create-users-table.sql` | Users table (id, username, password) |
| `V2__add-auth-provider-column.sql` | Adds auth_provider column |

## Frontend Build Integration

`build.gradle.kts` registers a `copyFrontend` task that:
1. Runs `bun run build` in `../frontend`
2. Copies `.output/public/` into `build/resources/main/public/`

This is wired to `processResources` so `./gradlew run` always includes a fresh frontend build.
