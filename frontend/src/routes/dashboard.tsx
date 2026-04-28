import { createSignal, onMount, Show } from "solid-js";
import { useNavigate } from "@solidjs/router";

export default function Dashboard() {
  const [userData, setUserData] = createSignal<any>(null);
  const [loading, setLoading] = createSignal(true);
  const navigate = useNavigate();

  onMount(async () => {
    const token = localStorage.getItem("token");
    if (!token) {
      navigate("/login");
      return;
    }

    try {
      const response = await fetch("http://localhost:8080/api/home", {
        headers: {
          Authorization: `Bearer ${token}`,
        },
      });

      if (response.ok) {
        const data = await response.json();
        setUserData(data);
      } else {
        localStorage.removeItem("token");
        navigate("/login");
      }
    } catch (err) {
      console.error(err);
      navigate("/login");
    } finally {
      setLoading(false);
    }
  });

  const handleLogout = () => {
    localStorage.removeItem("token");
    navigate("/login");
  };

  return (
    <div>
      <h1>Dashboard</h1>
      <Show when={!loading()} fallback={<p>Loading...</p>}>
        <Show when={userData()}>
          <p>Welcome, {userData().username}!</p>
          <button onClick={handleLogout}>Logout</button>
        </Show>
      </Show>
    </div>
  );
}
