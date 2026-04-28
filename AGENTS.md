# 🤖 AI Agents Documentation

This document provides context and guidelines for AI agents working on the **Universal Login** project.

## 🏗️ Architecture Decisions

### 1. Backend Security
We use `HttpRequestAuthenticationProvider` for a synchronous, request-aware authentication flow. This simplifies integration with Micronaut Data JDBC which is blocking by default.
- **Provider:** `AuthenticationProviderUserPassword`
- **Controller Protection:** Secured with `@Secured(SecurityRule.IS_AUTHENTICATED)`

### 2. Database & Persistence
- **H2 File-based:** Configured with `AUTO_SERVER=TRUE` in `application.properties` to allow concurrent connections (useful for debugging with external SQL tools).
- **Location:** `.temp/universallogin.mv.db`
- **Migrations:** Flyway is mandatory for all schema changes. Check `src/main/resources/db/migration`.

### 3. Frontend Routing
SolidStart file-based routing is used.
- `index.tsx`: Handles root redirection.
- `login.tsx`: Public login form.
- `dashboard.tsx`: Example of a protected route using `onMount` checks and `Bearer` token headers.

## 🛠️ Maintenance Tasks

### Adding new Dependencies
Always use the Gradle Version Catalog in `backend/gradle/libs.versions.toml`. Do not hardcode versions in `build.gradle.kts`.

### Adding new Users
Modify `DataInitializer.java` in the `backend.data` package to add new default records. This ensures consistency across development environments.

## ⚠️ Known Constraints
- **Java Version:** The project is configured for **Java 25**. Ensure your runtime environment supports this.
- **CORS:** Currently configured to allow `http://localhost:3000`. Update `application.properties` if the frontend port changes.

---

*Last Updated: 2026-04-29*
