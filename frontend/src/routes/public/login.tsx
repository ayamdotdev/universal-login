import { createSignal, onMount, For, Show } from "solid-js";
import { useNavigate, A } from "@solidjs/router";
import {
  login,
  loginLdap,
  getOidcRedirectUrl,
  getEntraIdOidcRedirectUrl,
  getGithubRedirectUrl,
  getGitlabRedirectUrl,
  getSamlRedirectUrl,
  getEntraIdSamlRedirectUrl,
} from "../../utils/api";
import type { AuthProvider } from "../../utils/api";

interface ProviderInfo {
  enabled: boolean;
  label: string;
  type: "form" | "redirect";
}

type ProvidersMap = Record<string, ProviderInfo>;

const REDIRECT_URLS: Record<string, () => string> = {
  saml: getSamlRedirectUrl,
  "entra-id-saml": getEntraIdSamlRedirectUrl,
  oidc: getOidcRedirectUrl,
  "entra-id-oidc": getEntraIdOidcRedirectUrl,
  github: getGithubRedirectUrl,
  gitlab: getGitlabRedirectUrl,
};

const REDIRECT_DESCRIPTIONS: Record<string, string> = {
  saml: "You will be redirected to your organization\u2019s SAML identity provider.",
  "entra-id-saml":
    "You will be redirected to Microsoft Entra ID for SAML authentication.",
  oidc: "You will be redirected to your OpenID Connect provider for authentication.",
  "entra-id-oidc":
    "You will be redirected to Microsoft Entra ID for authentication.",
  github: "You will be redirected to GitHub for authentication.",
  gitlab: "You will be redirected to GitLab for authentication.",
};

const REDIRECT_BUTTON_LABELS: Record<string, string> = {
  saml: "Sign In with SAML",
  "entra-id-saml": "Sign In with Microsoft Entra ID",
  oidc: "Sign In with OpenID Connect",
  "entra-id-oidc": "Sign In with Microsoft Entra ID",
  github: "Sign In with GitHub",
  gitlab: "Sign In with GitLab",
};

const FORM_DESCRIPTIONS: Record<string, string> = {
  local: "",
  ldap: "Authenticate using your corporate AD / LDAP credentials.",
  "windows-ad":
    "Authenticate using your Windows Active Directory credentials.",
};

const FORM_BUTTON_LABELS: Record<string, string> = {
  local: "Sign In",
  ldap: "Sign In with LDAP",
  "windows-ad": "Sign In with Windows AD",
};

export default function Login() {
  const [providers, setProviders] = createSignal<ProvidersMap>({});
  const [tab, setTab] = createSignal<string>("local");
  const [username, setUsername] = createSignal("");
  const [password, setPassword] = createSignal("");
  const [error, setError] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const navigate = useNavigate();

  onMount(async () => {
    try {
      const res = await fetch(
        `${import.meta.env.DEV ? "http://localhost:8080" : ""}/api/public/auth/providers`
      );
      if (res.ok) {
        const data: ProvidersMap = await res.json();
        setProviders(data);
        const enabled = Object.entries(data).find(([, v]) => v.enabled);
        if (enabled) setTab(enabled[0]);
      }
    } catch {
      setProviders({
        local: { enabled: true, label: "Username / Password", type: "form" },
      });
    }
  });

  const enabledProviders = () =>
    Object.entries(providers()).filter(([, v]) => v.enabled);

  const handleFormLogin = async (e: Event) => {
    e.preventDefault();
    setError("");
    setLoading(true);

    const key = tab();
    let result;
    if (key === "local") {
      result = await login(username(), password());
    } else {
      result = await loginLdap(username(), password());
    }

    setLoading(false);
    if (result.success && result.data?.access_token) {
      localStorage.setItem("token", result.data.access_token);
      navigate("/protected");
    } else {
      setError(result.error || "Login failed.");
    }
  };

  const handleRedirect = (key: string) => {
    const urlFn = REDIRECT_URLS[key];
    if (urlFn) {
      window.location.href = urlFn();
    }
  };

  return (
    <main style={{ padding: "2rem", "max-width": "480px", margin: "0 auto" }}>
      <h1>Sign In</h1>

      <Show when={enabledProviders().length > 0}>
        <div
          style={{
            display: "flex",
            "flex-wrap": "wrap",
            "border-bottom": "1px solid #ccc",
            "margin-bottom": "1rem",
          }}
        >
          <For each={enabledProviders()}>
            {([key, info]) => (
              <button
                onClick={() => {
                  setTab(key);
                  setError("");
                }}
                style={{
                  padding: "0.5rem 0.75rem",
                  border: "none",
                  background: tab() === key ? "#eee" : "transparent",
                  "border-bottom":
                    tab() === key
                      ? "2px solid #333"
                      : "2px solid transparent",
                  cursor: "pointer",
                  "font-size": "0.8rem",
                  "white-space": "nowrap",
                }}
              >
                {info.label}
              </button>
            )}
          </For>
        </div>
      </Show>

      {error() && (
        <p style={{ color: "red", background: "#fee", padding: "10px" }}>
          {error()}
        </p>
      )}

      <Show
        when={
          providers()[tab()]?.type === "form" ||
          !providers()[tab()]
        }
      >
        <form
          onSubmit={handleFormLogin}
          style={{
            display: "flex",
            "flex-direction": "column",
            gap: "10px",
          }}
        >
          <Show when={FORM_DESCRIPTIONS[tab()]}>
            <p style={{ "font-size": "0.85rem", color: "#666" }}>
              {FORM_DESCRIPTIONS[tab()]}
            </p>
          </Show>
          <label>
            Username
            <br />
            <input
              type="text"
              value={username()}
              onInput={(e) => setUsername(e.currentTarget.value)}
              style={{ width: "100%", padding: "0.4rem" }}
            />
          </label>
          <label>
            Password
            <br />
            <input
              type="password"
              value={password()}
              onInput={(e) => setPassword(e.currentTarget.value)}
              style={{ width: "100%", padding: "0.4rem" }}
            />
          </label>
          <button
            type="submit"
            disabled={loading()}
            style={{ padding: "0.5rem" }}
          >
            {loading()
              ? "Signing in..."
              : FORM_BUTTON_LABELS[tab()] || "Sign In"}
          </button>
        </form>
      </Show>

      <Show when={providers()[tab()]?.type === "redirect"}>
        <div
          style={{
            display: "flex",
            "flex-direction": "column",
            gap: "10px",
          }}
        >
          <p style={{ "font-size": "0.85rem", color: "#666" }}>
            {REDIRECT_DESCRIPTIONS[tab()] ||
              "You will be redirected for authentication."}
          </p>
          <button
            onClick={() => handleRedirect(tab())}
            style={{ padding: "0.5rem" }}
          >
            {REDIRECT_BUTTON_LABELS[tab()] || "Sign In"}
          </button>
        </div>
      </Show>

      <br />
      <A href="/">Back to Home</A>
    </main>
  );
}
