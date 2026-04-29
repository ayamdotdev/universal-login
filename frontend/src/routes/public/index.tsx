import { A } from "@solidjs/router";

export default function PublicHome() {
  return (
    <main style={{ padding: "2rem" }}>
      <h1>Public Page</h1>
      <p>This page is accessible without authentication.</p>
      <A href="/public/login">Go to Login</A>
      <br/>
      <A href="/">Back to Home</A>
    </main>
  );
}
