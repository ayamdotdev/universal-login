import { createSignal, onMount, Show, For } from "solid-js";
import { useNavigate, A } from "@solidjs/router";
import { register, getProviders } from "../../utils/api";
import type { AuthProviderInfo } from "../../utils/api";

export default function Register() {
  const [providers, setProviders] = createSignal<AuthProviderInfo[]>([]);
  const [selectedId, setSelectedId] = createSignal<number | null>(null);
  const [username, setUsername] = createSignal("");
  const [email, setEmail] = createSignal("");
  const [password, setPassword] = createSignal("");
  const [confirmPassword, setConfirmPassword] = createSignal("");
  const [error, setError] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const [success, setSuccess] = createSignal(false);
  const navigate = useNavigate();

  onMount(async () => {
    const list = await getProviders();
    const localProviders = list.filter((p) => p.type === "LOCAL");
    setProviders(localProviders);
    if (localProviders.length > 0) setSelectedId(localProviders[0].id);
  });

  const handleSubmit = async (e: Event) => {
    e.preventDefault();
    setError("");

    if (password() !== confirmPassword()) {
      setError("Passwords do not match");
      return;
    }

    if (password().length < 8) {
      setError("Password must be at least 8 characters");
      return;
    }

    setLoading(true);
    const result = await register(username(), password(), email(), selectedId());
    setLoading(false);

    if (result.success) {
      setSuccess(true);
    } else {
      setError(result.error || "Registration failed");
    }
  };

  return (
    <div>
      <h1>Create Account</h1>

      <Show when={success()}>
        <p style={{ color: "green" }}>Account created. <A href="/public/login">Sign in</A></p>
      </Show>

      <Show when={!success()}>
        <Show when={error()}>
          <p style={{ color: "red" }}>{error()}</p>
        </Show>

        <Show when={providers().length > 1}>
          <label>
            Realm
            <br />
            <select value={selectedId() ?? ""} onChange={(e) => setSelectedId(Number(e.currentTarget.value))}>
              <For each={providers()}>
                {(p) => <option value={p.id}>{p.name}</option>}
              </For>
            </select>
          </label>
        </Show>

        <form onSubmit={handleSubmit}>
          <label>
            Username
            <br />
            <input
              type="text"
              value={username()}
              onInput={(e) => setUsername(e.currentTarget.value)}
              required
              autocomplete="username"
            />
          </label>
          <br />
          <label>
            Email (optional)
            <br />
            <input
              type="email"
              value={email()}
              onInput={(e) => setEmail(e.currentTarget.value)}
              autocomplete="email"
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
              required
              minlength="8"
              autocomplete="new-password"
            />
          </label>
          <br />
          <label>
            Confirm Password
            <br />
            <input
              type="password"
              value={confirmPassword()}
              onInput={(e) => setConfirmPassword(e.currentTarget.value)}
              required
              autocomplete="new-password"
            />
          </label>
          <br />
          <button type="submit" disabled={loading()}>
            {loading() ? "Creating..." : "Create Account"}
          </button>
        </form>
      </Show>

      <br />
      <A href="/public/login">Already have an account? Sign in</A>
      <br />
      <A href="/">Home</A>
    </div>
  );
}
