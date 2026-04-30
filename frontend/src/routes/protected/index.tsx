import { createSignal, onMount, Show } from "solid-js";
import { useNavigate, A } from "@solidjs/router";
import { validateToken } from "../../utils/api";

export default function ProtectedHome() {
  const [isAuth, setIsAuth] = createSignal(false);
  const [loading, setLoading] = createSignal(true);
  const [countdown, setCountdown] = createSignal(5);
  const navigate = useNavigate();

  onMount(async () => {
    const params = new URLSearchParams(window.location.search);
    const urlToken = params.get("token");
    if (urlToken) {
      localStorage.setItem("token", urlToken);
      window.history.replaceState({}, "", "/ui/protected");
    }

    const token = localStorage.getItem("token");
    if (!token) {
      setIsAuth(false);
      setLoading(false);
      startCountdown();
    } else {
      const isValid = await validateToken();
      setIsAuth(isValid);
      setLoading(false);
      if (!isValid) startCountdown();
    }
  });

  function startCountdown() {
    const interval = setInterval(() => {
      setCountdown((c) => {
        if (c <= 1) {
          clearInterval(interval);
          navigate("/public/login");
          return 0;
        }
        return c - 1;
      });
    }, 1000);
  }

  return (
    <div>
      <Show when={!loading()} fallback={<p>Loading...</p>}>
        <Show
          when={isAuth()}
          fallback={
            <div>
              <h1>Access Denied</h1>
              <p>Redirecting to login in {countdown()}s...</p>
            </div>
          }
        >
          <h1>Protected Page</h1>
          <p>You are authenticated.</p>
          <button onClick={() => { localStorage.removeItem("token"); navigate("/public/login"); }}>
            Logout
          </button>
          <br /><br />
          <A href="/protected/mfa-setup">Setup Two-Factor Auth</A>
          <br />
          <A href="/protected/auth-manager">Auth Configuration Manager</A>
          <br />
          <A href="/">Home</A>
        </Show>
      </Show>
    </div>
  );
}
