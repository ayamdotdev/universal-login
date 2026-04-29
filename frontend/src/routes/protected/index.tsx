import { createSignal, onMount, Show } from "solid-js";
import { useNavigate, A } from "@solidjs/router";
import { validateToken } from "../../utils/api";

export default function ProtectedHome() {
  const [isAuth, setIsAuth] = createSignal(false);
  const [loading, setLoading] = createSignal(true);
  const [countdown, setCountdown] = createSignal(5);
  const navigate = useNavigate();

  onMount(async () => {
    const token = localStorage.getItem("token");
    if (!token) {
      setIsAuth(false);
      setLoading(false);
      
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
    } else {
      // Validate token with backend
      const isValid = await validateToken();
      setIsAuth(isValid);
      setLoading(false);
      
      if (!isValid) {
        // Token is invalid, start countdown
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
    }
  });

  return (
    <main style={{ padding: "2rem" }}>
      <Show when={!loading()} fallback={<p>Loading...</p>}>
        <Show 
          when={isAuth()} 
          fallback={
            <div>
              <h1>Access Denied</h1>
              <p>You must be logged in to view this page. Redirecting to login in {countdown()} seconds...</p>
            </div>
          }
        >
          <h1>Protected Page</h1>
          <p>Welcome! You are authenticated and viewing a protected route.</p>
          <button onClick={() => {
            localStorage.removeItem("token");
            navigate("/public/login");
          }}>Logout</button>
          <br/><br/>
          <A href="/">Back to Home</A>
        </Show>
      </Show>
    </main>
  );
}
