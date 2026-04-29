import { createSignal } from "solid-js";
import { useNavigate, A } from "@solidjs/router";
import {
  login,
  loginLdap,
  getOidcRedirectUrl,
  getSamlRedirectUrl,
} from "../../utils/api";
import type { AuthProvider } from "../../utils/api";

const TABS: { key: AuthProvider; label: string }[] = [
  { key: "local", label: "Username / Password" },
  { key: "ldap", label: "AD / LDAP" },
  { key: "saml", label: "SAML" },
  { key: "oidc", label: "OpenID Connect" },
];

export default function Login() {
  const [tab, setTab] = createSignal<AuthProvider>("local");
  const [username, setUsername] = createSignal("");
  const [password, setPassword] = createSignal("");
  const [error, setError] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const navigate = useNavigate();

  const handleLocalLogin = async (e: Event) => {
    e.preventDefault();
    setError("");
    setLoading(true);
    const result = await login(username(), password());
    setLoading(false);
    if (result.success && result.data?.access_token) {
      localStorage.setItem("token", result.data.access_token);
      navigate("/protected");
    } else {
      setError(result.error || "Login failed.");
    }
  };

  const handleLdapLogin = async (e: Event) => {
    e.preventDefault();
    setError("");
    setLoading(true);
    const result = await loginLdap(username(), password());
    setLoading(false);
    if (result.success && result.data?.access_token) {
      localStorage.setItem("token", result.data.access_token);
      navigate("/protected");
    } else {
      setError(result.error || "LDAP login failed.");
    }
  };

  return (
    <main style={{ padding: "2rem", "max-width": "480px", margin: "0 auto" }}>
      <h1>Sign In</h1>

      <div
        style={{
          display: "flex",
          "border-bottom": "1px solid #ccc",
          "margin-bottom": "1rem",
        }}
      >
        {TABS.map((t) => (
          <button
            onClick={() => {
              setTab(t.key);
              setError("");
            }}
            style={{
              padding: "0.5rem 1rem",
              border: "none",
              background: tab() === t.key ? "#eee" : "transparent",
              "border-bottom":
                tab() === t.key
                  ? "2px solid #333"
                  : "2px solid transparent",
              cursor: "pointer",
              "font-size": "0.85rem",
            }}
          >
            {t.label}
          </button>
        ))}
      </div>

      {error() && (
        <p style={{ color: "red", background: "#fee", padding: "10px" }}>
          {error()}
        </p>
      )}

      {tab() === "local" && (
        <form
          onSubmit={handleLocalLogin}
          style={{
            display: "flex",
            "flex-direction": "column",
            gap: "10px",
          }}
        >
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
          <button type="submit" disabled={loading()} style={{ padding: "0.5rem" }}>
            {loading() ? "Signing in..." : "Sign In"}
          </button>
        </form>
      )}

      {tab() === "ldap" && (
        <form
          onSubmit={handleLdapLogin}
          style={{
            display: "flex",
            "flex-direction": "column",
            gap: "10px",
          }}
        >
          <p style={{ "font-size": "0.85rem", color: "#666" }}>
            Authenticate using your corporate AD / LDAP credentials.
          </p>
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
          <button type="submit" disabled={loading()} style={{ padding: "0.5rem" }}>
            {loading() ? "Signing in..." : "Sign In with LDAP"}
          </button>
        </form>
      )}

      {tab() === "saml" && (
        <div
          style={{
            display: "flex",
            "flex-direction": "column",
            gap: "10px",
          }}
        >
          <p style={{ "font-size": "0.85rem", color: "#666" }}>
            You will be redirected to your organization's SAML identity provider.
          </p>
          <button
            onClick={() => {
              window.location.href = getSamlRedirectUrl();
            }}
            style={{ padding: "0.5rem" }}
          >
            Sign In with SAML
          </button>
        </div>
      )}

      {tab() === "oidc" && (
        <div
          style={{
            display: "flex",
            "flex-direction": "column",
            gap: "10px",
          }}
        >
          <p style={{ "font-size": "0.85rem", color: "#666" }}>
            You will be redirected to your OpenID Connect provider for
            authentication.
          </p>
          <button
            onClick={() => {
              window.location.href = getOidcRedirectUrl();
            }}
            style={{ padding: "0.5rem" }}
          >
            Sign In with OpenID Connect
          </button>
        </div>
      )}

      <br />
      <A href="/">Back to Home</A>
    </main>
  );
}
