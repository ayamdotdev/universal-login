# API Reference

Base URL: `http://localhost:8080`

## Authentication Endpoints

### POST /api/public/login

Local username/password login. Issues JWT on success.

**Request:**

```json
{
  "username": "admin",
  "password": "admin"
}
```

**Response (200):**

```json
{
  "access_token": "eyJhbGciOiJIUzI1NiJ9...",
  "token_type": "bearer"
}
```

**Response (401):** Invalid credentials.

---

### POST /api/public/auth/login/ldap

LDAP/AD authentication. Backend binds to LDAP server with the provided credentials.

**Request:**

```json
{
  "username": "user@domain.com",
  "password": "secret"
}
```

**Response (200):**

```json
{
  "access_token": "eyJhbGciOiJIUzI1NiJ9...",
  "token_type": "bearer"
}
```

**Response (401):** Invalid credentials or LDAP bind failure.

---

### GET /api/public/auth/saml/generic/redirect

Initiates SAML SP-initiated SSO. Redirects browser to the configured IdP SSO URL with a SAML AuthnRequest.

**Response (302):** Redirect to IdP with `SAMLRequest` and `RelayState` query parameters.

---

### POST /api/public/auth/saml/generic/acs

SAML Assertion Consumer Service endpoint. Receives the SAML Response from the IdP after user authentication.

**Request (form-encoded):**

```
SAMLResponse=<base64-encoded-saml-response>&RelayState=<state>
```

**Response (200):**

```json
{
  "access_token": "eyJhbGciOiJIUzI1NiJ9...",
  "token_type": "bearer",
  "username": "user@example.com"
}
```

**Response (401):** Failed to extract identity from SAML response.

---

### GET /api/public/auth/saml/entra-id/redirect

Initiates Microsoft Entra ID SAML SSO.

**Response (302):** Redirect to Microsoft Entra ID SAML SSO URL.

---

### POST /api/public/auth/saml/entra-id/acs

Entra ID SAML Assertion Consumer Service. Same format as generic SAML ACS.

---

### GET /oauth/authorization/generic-oauth

Initiates generic OIDC Authorization Code flow. Redirects to the configured OIDC provider. Handled automatically by Micronaut Security OAuth2.

**Response (302):** Redirect to OIDC provider's authorization endpoint.

---

### GET /oauth/authorization/entra-id-oidc

Initiates Microsoft Entra ID OIDC flow.

**Response (302):** Redirect to Microsoft Entra ID authorization endpoint.

---

### GET /oauth/authorization/github

Initiates GitHub OIDC flow.

**Response (302):** Redirect to GitHub authorization endpoint.

---

### GET /oauth/authorization/gitlab

Initiates GitLab OIDC flow.

**Response (302):** Redirect to GitLab authorization endpoint.

---

### GET /oauth/callback/generic-oauth

OIDC callback endpoint. Receives authorization code from OIDC provider, exchanges for tokens, and issues JWT. Handled automatically by Micronaut Security OAuth2.

**Response:** JWT issued (format depends on Micronaut Security configuration).

---

## Provider Info

### GET /api/public/auth/providers

Returns available authentication providers and their status. Providers are dynamically toggled via environment variables.

**Response (200):**

```json
{
  "local": { "enabled": true, "label": "Username / Password", "type": "form" },
  "ldap": { "enabled": false, "label": "AD / LDAP", "type": "form" },
  "windows-ad": { "enabled": false, "label": "Windows Active Directory", "type": "form" },
  "saml": { "enabled": false, "label": "SAML", "type": "redirect" },
  "entra-id-saml": { "enabled": false, "label": "Microsoft Entra ID (SAML)", "type": "redirect" },
  "oidc": { "enabled": false, "label": "OpenID Connect", "type": "redirect" },
  "entra-id-oidc": { "enabled": false, "label": "Microsoft Entra ID (OIDC)", "type": "redirect" },
  "github": { "enabled": false, "label": "GitHub", "type": "redirect" },
  "gitlab": { "enabled": false, "label": "GitLab", "type": "redirect" }
}
```

---

## Protected Endpoints

All protected endpoints require `Authorization: Bearer <token>` header.

### GET /api/protected/home

Returns the authenticated user's username.

**Request:**

```
GET /api/protected/home
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9...
```

**Response (200):**

```json
{
  "username": "admin"
}
```

**Response (401):** Missing, invalid, or expired token.

---

## Static Content

### GET /

Redirects to `/ui/`.

**Response (302):** `Location: /ui/`

---

### GET /ui/{path}

Serves the SolidStart SPA. All paths under `/ui/` that don't match a static file fall back to `classpath:public/index.html` for client-side routing.

**Response (200):** HTML content (SPA).

---

## Error Responses

All API endpoints return errors in a consistent format:

```json
{
  "error": "Description of what went wrong"
}
```

| Status | Meaning |
|--------|---------|
| 400 | Bad request (missing parameters) |
| 401 | Unauthorized (invalid/missing credentials or token) |
| 500 | Internal server error (token generation failure) |
