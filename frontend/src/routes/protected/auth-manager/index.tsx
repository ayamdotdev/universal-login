import { createSignal, onMount, For, Show } from "solid-js";
import { A } from "@solidjs/router";
import {
  listAuthConfigs,
  createAuthConfig,
  updateAuthConfig,
  deleteAuthConfig,
} from "../../../utils/api";
import type { AuthConfigResponse } from "../../../utils/api";

type AuthType = "LOCAL" | "LDAP" | "AD" | "SAML" | "OIDC" | "OAUTH2";

const AUTH_TYPES: { value: AuthType; label: string }[] = [
  { value: "LOCAL", label: "Local Database" },
  { value: "LDAP", label: "LDAP" },
  { value: "AD", label: "Active Directory" },
  { value: "SAML", label: "SAML" },
  { value: "OIDC", label: "OpenID Connect" },
  { value: "OAUTH2", label: "OAuth2" },
];

interface ConfigField {
  key: string;
  label: string;
  type: "text" | "password" | "url";
  placeholder: string;
}

const TYPE_FIELDS: Record<AuthType, ConfigField[]> = {
  LOCAL: [
    { key: "description", label: "Description", type: "text", placeholder: "e.g. Secondary Database" },
    { key: "hostname", label: "Hostname", type: "text", placeholder: "localhost" },
    { key: "port", label: "Port", type: "text", placeholder: "5432" },
    { key: "databaseType", label: "Database Type", type: "text", placeholder: "h2 / postgresql / mysql" },
    { key: "databaseName", label: "Database Name", type: "text", placeholder: "universallogin" },
    { key: "dbUsername", label: "Database Username", type: "text", placeholder: "sa" },
    { key: "dbPassword", label: "Database Password", type: "password", placeholder: "" },
    { key: "userTable", label: "User Table", type: "text", placeholder: "users" },
    { key: "usernameColumn", label: "Username Column", type: "text", placeholder: "USERNAME" },
    { key: "credentialTable", label: "Credential Table", type: "text", placeholder: "user_credentials" },
    { key: "passwordColumn", label: "Password Hash Column", type: "text", placeholder: "PASSWORD_HASH" },
    { key: "mfaColumn", label: "MFA Secret Column", type: "text", placeholder: "MFA_SECRET_ENC" },
    { key: "failedCountColumn", label: "Failed Count Column", type: "text", placeholder: "FAILED_LOGIN_COUNT" },
    { key: "lockoutColumn", label: "Lockout Column", type: "text", placeholder: "LOCKOUT_UNTIL" },
  ],
  LDAP: [
    { key: "description", label: "Description", type: "text", placeholder: "e.g. Corporate LDAP" },
    { key: "serverUrl", label: "Server URL", type: "url", placeholder: "ldap://localhost:389" },
    { key: "baseDn", label: "Base DN", type: "text", placeholder: "dc=example,dc=com" },
    { key: "managerDn", label: "Manager DN", type: "text", placeholder: "cn=admin,dc=example,dc=com" },
    { key: "managerPassword", label: "Manager Password", type: "password", placeholder: "" },
    { key: "userSearchFilter", label: "User Search Filter", type: "text", placeholder: "(uid={0})" },
  ],
  AD: [
    { key: "description", label: "Description", type: "text", placeholder: "e.g. Windows AD" },
    { key: "serverUrl", label: "Server URL", type: "url", placeholder: "ldap://ad.example.com:389" },
    { key: "domain", label: "Domain", type: "text", placeholder: "example.com" },
  ],
  SAML: [
    { key: "description", label: "Description", type: "text", placeholder: "e.g. Okta SAML" },
    { key: "registrationId", label: "Registration ID", type: "text", placeholder: "okta-saml" },
    { key: "idpEntityId", label: "IdP Entity ID", type: "url", placeholder: "https://idp.example.com/saml" },
    { key: "idpSsoUrl", label: "IdP SSO URL", type: "url", placeholder: "https://idp.example.com/saml/sso" },
    { key: "idpCertificate", label: "IdP Certificate (PEM)", type: "text", placeholder: "-----BEGIN CERTIFICATE-----..." },
    { key: "spEntityId", label: "SP Entity ID", type: "text", placeholder: "https://your-app.example.com" },
  ],
  OIDC: [
    { key: "description", label: "Description", type: "text", placeholder: "e.g. Keycloak OIDC" },
    { key: "registrationId", label: "Registration ID", type: "text", placeholder: "keycloak" },
    { key: "issuerUrl", label: "Issuer URL", type: "url", placeholder: "https://keycloak.example.com/realms/master" },
    { key: "clientId", label: "Client ID", type: "text", placeholder: "" },
    { key: "clientSecret", label: "Client Secret", type: "password", placeholder: "" },
    { key: "redirectUri", label: "Redirect URI", type: "url", placeholder: "http://localhost:8080/login/oauth2/code/{registrationId}" },
    { key: "scopes", label: "Scopes (comma-separated)", type: "text", placeholder: "openid,profile,email" },
  ],
  OAUTH2: [
    { key: "description", label: "Description", type: "text", placeholder: "e.g. Custom OAuth2" },
    { key: "registrationId", label: "Registration ID", type: "text", placeholder: "custom-oauth" },
    { key: "authorizationUrl", label: "Authorization URL", type: "url", placeholder: "https://provider.com/oauth/authorize" },
    { key: "tokenUrl", label: "Token URL", type: "url", placeholder: "https://provider.com/oauth/token" },
    { key: "userInfoUrl", label: "User Info URL", type: "url", placeholder: "https://provider.com/api/user" },
    { key: "clientId", label: "Client ID", type: "text", placeholder: "" },
    { key: "clientSecret", label: "Client Secret", type: "password", placeholder: "" },
    { key: "scopes", label: "Scopes (comma-separated)", type: "text", placeholder: "read,write" },
  ],
};

function emptyConfig(type: AuthType): Record<string, string> {
  const fields = TYPE_FIELDS[type];
  const config: Record<string, string> = {};
  for (const f of fields) config[f.key] = "";
  return config;
}

export default function AuthManager() {
  const [configs, setConfigs] = createSignal<AuthConfigResponse[]>([]);
  const [editing, setEditing] = createSignal<AuthConfigResponse | null>(null);
  const [formName, setFormName] = createSignal("");
  const [formType, setFormType] = createSignal<AuthType>("LOCAL");
  const [formEnabled, setFormEnabled] = createSignal(true);
  const [formConfig, setFormConfig] = createSignal<Record<string, string>>({});
  const [message, setMessage] = createSignal("");
  const [error, setError] = createSignal("");

  onMount(loadConfigs);

  async function loadConfigs() {
    const list = await listAuthConfigs();
    setConfigs(list);
  }

  function startCreate() {
    setEditing(null);
    setFormName("");
    setFormType("LOCAL");
    setFormEnabled(true);
    setFormConfig(emptyConfig("LOCAL"));
    setMessage("");
    setError("");
  }

  function startEdit(config: AuthConfigResponse) {
    setEditing(config);
    setFormName(config.name);
    setFormType(config.type as AuthType);
    setFormEnabled(config.enabled ?? true);

    let parsed: Record<string, any> = {};
    try {
      if (config.configJson) parsed = JSON.parse(config.configJson);
      else if (config.config) parsed = config.config;
    } catch {}

    const fields = TYPE_FIELDS[config.type as AuthType] || [];
    const values: Record<string, string> = {};
    for (const f of fields) {
      values[f.key] = parsed[f.key] ?? "";
    }
    setFormConfig(values);
    setMessage("");
    setError("");
  }

  function handleTypeChange(type: AuthType) {
    setFormType(type);
    setFormConfig(emptyConfig(type));
  }

  function setConfigField(key: string, value: string) {
    setFormConfig((prev) => ({ ...prev, [key]: value }));
  }

  async function handleSave(e: Event) {
    e.preventDefault();
    setMessage("");
    setError("");

    const payload = {
      name: formName(),
      type: formType(),
      enabled: formEnabled(),
      configJson: JSON.stringify(formConfig()),
    };

    const ed = editing();
    const result = ed
      ? await updateAuthConfig(ed.id, payload)
      : await createAuthConfig(payload);

    if (result) {
      setMessage(ed ? "Updated" : "Created");
      setEditing(null);
      await loadConfigs();
    } else {
      setError("Save failed");
    }
  }

  async function handleDelete(id: number) {
    if (!confirm("Delete this auth config?")) return;
    const ok = await deleteAuthConfig(id);
    if (ok) {
      setMessage("Deleted");
      if (editing()?.id === id) setEditing(null);
      await loadConfigs();
    } else {
      setError("Delete failed");
    }
  }

  return (
    <div>
      <h1>Auth Configuration Manager</h1>
      <A href="/protected">Back to Protected</A>
      <hr />

      <Show when={message()}>
        <p style={{ color: "green" }}>{message()}</p>
      </Show>
      <Show when={error()}>
        <p style={{ color: "red" }}>{error()}</p>
      </Show>

      <h2>Configured Providers</h2>
      <table border="1" cellpadding="4" cellspacing="0">
        <thead>
          <tr>
            <th>ID</th>
            <th>Name</th>
            <th>Type</th>
            <th>Enabled</th>
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          <Show when={configs().length === 0}>
            <tr>
              <td colspan="5">No auth configs yet.</td>
            </tr>
          </Show>
          <For each={configs()}>
            {(c) => (
              <tr>
                <td>{c.id}</td>
                <td>{c.name}</td>
                <td>{c.type}</td>
                <td>{c.enabled ? "Yes" : "No"}</td>
                <td>
                  <button onClick={() => startEdit(c)}>Edit</button>
                  {" "}
                  <button onClick={() => handleDelete(c.id)}>Delete</button>
                </td>
              </tr>
            )}
          </For>
        </tbody>
      </table>
      <br />
      <button onClick={startCreate}>+ Add New Config</button>

      <Show when={editing() !== null || formName() !== "" || formConfig() && Object.keys(formConfig()).length > 0}>
        <hr />
        <h2>{editing() ? `Edit: ${editing()!.name}` : "New Auth Config"}</h2>
        <form onSubmit={handleSave}>
          <label>
            Name
            <br />
            <input
              type="text"
              value={formName()}
              onInput={(e) => setFormName(e.currentTarget.value)}
              required
            />
          </label>
          <br />

          <label>
            Type
            <br />
            <select
              value={formType()}
              onChange={(e) => handleTypeChange(e.currentTarget.value as AuthType)}
              disabled={!!editing()}
            >
              <For each={AUTH_TYPES}>
                {(t) => <option value={t.value}>{t.label}</option>}
              </For>
            </select>
          </label>
          <br />

          <label>
            <input
              type="checkbox"
              checked={formEnabled()}
              onChange={(e) => setFormEnabled(e.currentTarget.checked)}
            />
            Enabled
          </label>
          <br />
          <br />

          <fieldset>
            <legend>Configuration</legend>
            <For each={TYPE_FIELDS[formType()]}>
              {(field) => (
                <div>
                  <label>
                    {field.label}
                    <br />
                    <input
                      type={field.type}
                      value={formConfig()[field.key] ?? ""}
                      onInput={(e) => setConfigField(field.key, e.currentTarget.value)}
                      placeholder={field.placeholder}
                    />
                  </label>
                  <br />
                </div>
              )}
            </For>
          </fieldset>
          <br />

          <button type="submit">{editing() ? "Update" : "Create"}</button>
          {" "}
          <button type="button" onClick={() => { setEditing(null); setFormName(""); setFormConfig({}); }}>
            Cancel
          </button>
        </form>
      </Show>
    </div>
  );
}
