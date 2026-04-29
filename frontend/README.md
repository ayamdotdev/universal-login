# Frontend — SolidStart SPA

CSR-only SolidStart application served at `/ui/` by the Micronaut backend.

## Commands

```bash
# Install dependencies
bun install

# Dev server (port 3000)
bun run dev

# Production build (outputs to .output/public/)
bun run build
```

Always use `bun`. Never use `npm`.

## Dev Server Notes

The Vinxi dev server runs on port 3000. Because the app uses `baseURL: "/ui"`, routes are registered under `/ui/`. Navigate to `http://localhost:3000/ui/` directly — the root `/` returns 503 on the dev server (the production backend correctly redirects `/` to `/ui/`).

## Source Layout

```
src/
├── app.tsx              # Root component with <Router base="/ui">
├── entry-client.tsx     # Client-side mount point
├── entry-server.tsx     # SSR entry (unused in CSR mode)
├── app.css              # Global styles
├── utils/
│   └── api.ts           # Auth helpers: login, loginLdap, validateToken, fetchWithAuth
└── routes/
    ├── index.tsx                  # Home page — links to public/protected
    ├── public/
    │   ├── index.tsx              # Public landing page
    │   └── login.tsx              # Multi-auth login (local, LDAP, SAML, OIDC tabs)
    └── protected/
        └── index.tsx              # Protected page — validates JWT, shows content
```

## Configuration

`app.config.ts`:

| Setting | Value | Purpose |
|---------|-------|---------|
| `ssr` | `false` | CSR-only, no server-side rendering |
| `server.preset` | `"static"` | Build as static files |
| `server.baseURL` | `"/ui"` | All routes/assets served under `/ui` |
| `server.prerender` | disabled | No pre-rendering |

## Routing

File-based routing via SolidStart. The `<Router>` component in `app.tsx` has `base="/ui"` so all route paths are relative to `/ui/`.

| Route | File | Description |
|-------|------|-------------|
| `/ui/` | `routes/index.tsx` | Home with links |
| `/ui/public` | `routes/public/index.tsx` | Public page |
| `/ui/public/login` | `routes/public/login.tsx` | Login (4 auth methods) |
| `/ui/protected` | `routes/protected/index.tsx` | JWT-protected page |

## Auth Flow

1. User visits `/ui/public/login` and selects an auth method
2. **Local/LDAP:** Form POST to backend API, receives JWT, stores in `localStorage`
3. **OIDC/SAML:** Browser redirects to backend endpoint, then to external IdP, back to backend, which issues JWT
4. Subsequent requests include `Authorization: Bearer <token>` header via `fetchWithAuth()`
5. Protected routes call `validateToken()` on mount to verify JWT with backend
