import { A } from "@solidjs/router";

export default function Home() {
  return (
    <main style={{ padding: "2rem" }}>
      <h1>Universal Login</h1>
      <ul>
        <li><A href="/public">Public Page</A></li>
        <li><A href="/protected">Protected Page</A></li>
      </ul>
    </main>
  );
}
