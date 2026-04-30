import { createSignal, Show } from "solid-js";
import { A } from "@solidjs/router";
import { mfaSetup, mfaVerifySetup } from "../../../utils/api";

export default function MfaSetup() {
  const [secret, setSecret] = createSignal("");
  const [otpauthUrl, setOtpauthUrl] = createSignal("");
  const [code, setCode] = createSignal("");
  const [error, setError] = createSignal("");
  const [message, setMessage] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const [setupDone, setSetupDone] = createSignal(false);
  const [enabled, setEnabled] = createSignal(false);

  const handleSetup = async () => {
    setError("");
    setLoading(true);
    const result = await mfaSetup();
    setLoading(false);

    if (result.success && result.data) {
      setSecret(result.data.secret);
      setOtpauthUrl(result.data.otpauth_url);
      setSetupDone(true);
    } else {
      setError(result.error || "Failed to start MFA setup");
    }
  };

  const handleVerify = async (e: Event) => {
    e.preventDefault();
    setError("");
    setLoading(true);
    const result = await mfaVerifySetup(code());
    setLoading(false);

    if (result.success) {
      setEnabled(true);
      setMessage("MFA enabled successfully!");
    } else {
      setError(result.error || "Invalid code");
    }
  };

  return (
    <div>
      <h1>Two-Factor Authentication Setup</h1>
      <A href="/protected">Back to Protected</A>
      <hr />

      <Show when={error()}>
        <p style={{ color: "red" }}>{error()}</p>
      </Show>
      <Show when={message()}>
        <p style={{ color: "green" }}>{message()}</p>
      </Show>

      <Show when={enabled()}>
        <p>Your account now has two-factor authentication enabled.</p>
        <p>Each time you sign in, you will need a code from your authenticator app.</p>
        <A href="/protected">Back</A>
      </Show>

      <Show when={!enabled()}>
        <Show when={!setupDone()}>
          <p>Enable TOTP-based two-factor authentication for your account.</p>
          <p>After setup, you will need an authenticator app (Google Authenticator, Authy, etc.) to sign in.</p>
          <button onClick={handleSetup} disabled={loading()}>
            {loading() ? "Generating..." : "Begin Setup"}
          </button>
        </Show>

        <Show when={setupDone() && !enabled()}>
          <p>Scan this QR code in your authenticator app, or enter the secret manually:</p>
          <pre>{otpauthUrl()}</pre>
          <p><strong>Secret:</strong> <code>{secret()}</code></p>
          <p>Enter the 6-digit code from your app to confirm setup:</p>
          <form onSubmit={handleVerify}>
            <label>
              Verification Code
              <br />
              <input
                type="text"
                value={code()}
                onInput={(e) => setCode(e.currentTarget.value)}
                maxlength="6"
                autocomplete="one-time-code"
              />
            </label>
            <br />
            <button type="submit" disabled={loading()}>
              {loading() ? "Verifying..." : "Confirm & Enable"}
            </button>
          </form>
        </Show>
      </Show>
    </div>
  );
}
