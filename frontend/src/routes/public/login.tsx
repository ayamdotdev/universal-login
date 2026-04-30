import { createSignal, onMount, Show, For } from "solid-js";
import { useNavigate, A } from "@solidjs/router";
import { getProviders, loginWithConfig, getRedirectUrl, verifyMfa, getSetupStatus } from "../../utils/api";
import type { AuthProviderInfo } from "../../utils/api";

const TYPE_LABELS: Record<string, string> = {
  LOCAL: "Local",
  LDAP: "LDAP",
  AD: "Active Directory",
  SAML: "SAML",
  OIDC: "OpenID Connect",
  OAUTH2: "OAuth2",
};

const FORM_TYPES = new Set(["LOCAL", "LDAP", "AD"]);
const REDIRECT_TYPES = new Set(["SAML", "OIDC", "OAUTH2"]);

export default function Login() {
  const [providers, setProviders] = createSignal<AuthProviderInfo[]>([]);
  const [selectedId, setSelectedId] = createSignal<number | null>(null);
  const [username, setUsername] = createSignal("");
  const [password, setPassword] = createSignal("");
  const [error, setError] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const [mfaRequired, setMfaRequired] = createSignal(false);
  const [mfaSessionId, setMfaSessionId] = createSignal("");
  const [mfaCode, setMfaCode] = createSignal("");

  const navigate = useNavigate();

  onMount(async () => {
    const needsSetup = await getSetupStatus();
    if (needsSetup) {
      navigate("/public/setup");
      return;
    }

    const list = await getProviders();
    setProviders(list);
    if (list.length > 0) setSelectedId(list[0].id);
  });

  const selected = () => providers().find((p) => p.id === selectedId());

  const handleFormLogin = async (e: Event) => {
    e.preventDefault();
    setError("");
    setLoading(true);
    const id = selectedId();
    if (!id) { setError("No auth config selected"); setLoading(false); return; }

    const result = await loginWithConfig(id, username(), password());
    setLoading(false);

    if (!result.success) {
      setError(result.error || "Login failed");
      return;
    }

    if (result.data?.mfa_required) {
      setMfaRequired(true);
      setMfaSessionId(result.data.mfa_session_id!);
      return;
    }

    if (result.data?.access_token) {
      localStorage.setItem("token", result.data.access_token);
      navigate("/protected");
    }
  };

  const handleMfaVerify = async (e: Event) => {
    e.preventDefault();
    setError("");
    setLoading(true);

    const result = await verifyMfa(mfaSessionId(), mfaCode());
    setLoading(false);

    if (!result.success) {
      setError(result.error || "Invalid code");
      return;
    }

    if (result.data?.access_token) {
      localStorage.setItem("token", result.data.access_token);
      navigate("/protected");
    }
  };

  const handleRedirect = async () => {
    const id = selectedId();
    if (!id) return;
    const url = await getRedirectUrl(id);
    if (url) {
      window.location.href = url;
    } else {
      setError("Could not get redirect URL");
    }
  };

  return (
    <div>
      <h1>Login</h1>

      <Show when={providers().length === 0}>
        <p>No auth providers configured. <A href="/protected/auth-manager">Configure one</A></p>
      </Show>

      <Show when={mfaRequired()}>
        <div>
          <h2>Two-Factor Authentication</h2>
          <p>Enter the 6-digit code from your authenticator app.</p>
          <form onSubmit={handleMfaVerify}>
            <label>
              Code
              <br />
              <input
                type="text"
                value={mfaCode()}
                onInput={(e) => setMfaCode(e.currentTarget.value)}
                maxlength="6"
                autocomplete="one-time-code"
              />
            </label>
            <br />
            <button type="submit" disabled={loading()}>
              {loading() ? "Verifying..." : "Verify"}
            </button>
          </form>
        </div>
      </Show>

      <Show when={!mfaRequired() && providers().length > 0}>
        <label>
          Realm
          <br />
          <select
            value={selectedId() ?? ""}
            onChange={(e) => {
              setSelectedId(Number(e.currentTarget.value));
              setError("");
            }}
          >
            <For each={providers()}>
              {(p) => (
                <option value={p.id}>
                  {p.name} ({TYPE_LABELS[p.type] || p.type})
                </option>
              )}
            </For>
          </select>
        </label>

        <Show when={selected()}>
          <p style={{ "font-size": "0.85rem", color: "#666" }}>
            {selected()?.config?.description || ""}
          </p>
        </Show>

        <Show when={error()}>
          <p style={{ color: "red" }}>{error()}</p>
        </Show>

        <Show when={selected() && FORM_TYPES.has(selected()!.type)}>
          <form onSubmit={handleFormLogin}>
            <label>
              Username
              <br />
              <input
                type="text"
                value={username()}
                onInput={(e) => setUsername(e.currentTarget.value)}
                autocomplete="username"
              />
            </label>
            <br />
            <label>
              Password
              <br />
              <input
                type="password"
                value={password()}
                onInput={(e) => setPassword(e.currentTarget.value)}
                autocomplete="current-password"
              />
            </label>
            <br />
            <button type="submit" disabled={loading()}>
              {loading() ? "Signing in..." : "Sign In"}
            </button>
          </form>
        </Show>

        <Show when={selected() && REDIRECT_TYPES.has(selected()!.type)}>
          <button onClick={handleRedirect}>
            Sign In with {selected()?.name}
          </button>
        </Show>
      </Show>

      <br />
      <A href="/public/register">Create Account</A>
      <br />
      <A href="/">Home</A>
    </div>
  );
}
