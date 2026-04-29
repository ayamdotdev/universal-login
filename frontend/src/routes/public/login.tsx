import { createSignal } from "solid-js";
import { useNavigate, A } from "@solidjs/router";
import { login } from "../../utils/api";

export default function Login() {
  const [username, setUsername] = createSignal("");
  const [password, setPassword] = createSignal("");
  const [error, setError] = createSignal("");
  const navigate = useNavigate();

  const handleLogin = async (e: Event) => {
    e.preventDefault();
    setError("");

    const result = await login(username(), password());
    
    if (result.success && result.data?.access_token) {
      localStorage.setItem("token", result.data.access_token);
      navigate("/protected");
    } else {
      setError(result.error || "Login failed. Check your credentials.");
    }
  };

  return (
    <main style={{ padding: "2rem" }}>
      <h1>Login</h1>
      {error() && <p style={{ color: "red", background: "#fee", padding: "10px" }}>{error()}</p>}
      <form onSubmit={handleLogin} style={{ display: "flex", "flex-direction": "column", "max-width": "300px", gap: "10px" }}>
        <label>
          Username:<br/>
          <input
            type="text"
            value={username()}
            onInput={(e) => setUsername(e.currentTarget.value)}
            style={{ width: "100%" }}
          />
        </label>
        <label>
          Password:<br/>
          <input
            type="password"
            value={password()}
            onInput={(e) => setPassword(e.currentTarget.value)}
            style={{ width: "100%" }}
          />
        </label>
        <button type="submit">Login</button>
      </form>
      <br/>
      <A href="/">Back to Home</A>
    </main>
  );
}
