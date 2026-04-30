import { createSignal, Show } from "solid-js";
import { useNavigate, A } from "@solidjs/router";
import { setupDatabase, testConnection } from "../../utils/api";

const DB_TYPES = [
  { value: "h2", label: "H2 (Embedded)" },
  { value: "postgresql", label: "PostgreSQL" },
  { value: "mysql", label: "MySQL" },
  { value: "mariadb", label: "MariaDB" },
  { value: "mssql", label: "MS SQL Server" },
  { value: "oracle", label: "Oracle" },
];

const DEFAULT_PORTS: Record<string, string> = {
  h2: "9092",
  postgresql: "5432",
  mysql: "3306",
  mariadb: "3306",
  mssql: "1433",
  oracle: "1521",
};

export default function Setup() {
  const navigate = useNavigate();
  const [step, setStep] = createSignal(1);
  const [dbType, setDbType] = createSignal("h2");
  const [hostname, setHostname] = createSignal("localhost");
  const [port, setPort] = createSignal("9092");
  const [dbName, setDbName] = createSignal("universallogin");
  const [dbUser, setDbUser] = createSignal("sa");
  const [dbPass, setDbPass] = createSignal("");
  const [adminUser, setAdminUser] = createSignal("admin");
  const [adminPass, setAdminPass] = createSignal("");
  const [adminPassConfirm, setAdminPassConfirm] = createSignal("");
  const [adminEmail, setAdminEmail] = createSignal("");
  const [error, setError] = createSignal("");
  const [message, setMessage] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const [connected, setConnected] = createSignal(false);

  const handleTypeChange = (type: string) => {
    setDbType(type);
    setPort(DEFAULT_PORTS[type] || "5432");
    if (type === "h2") {
      setHostname("");
      setDbUser("sa");
      setDbPass("");
    } else {
      setHostname("localhost");
    }
  };

  const handleTestConnection = async () => {
    setError("");
    setLoading(true);
    const result = await testConnection({
      hostname: hostname(),
      port: port(),
      databaseType: dbType(),
      databaseName: dbName(),
      dbUsername: dbUser(),
      dbPassword: dbPass(),
    });
    setLoading(false);

    if (result.success && result.data?.connected) {
      setConnected(true);
      setMessage("Connection successful!");
    } else {
      setConnected(false);
      setError(result.data?.error || result.error || "Connection failed");
    }
  };

  const handleNext = () => {
    setError("");
    setStep(2);
  };

  const handleSetup = async (e: Event) => {
    e.preventDefault();
    setError("");

    if (adminPass() !== adminPassConfirm()) {
      setError("Passwords do not match");
      return;
    }
    if (adminPass().length < 8) {
      setError("Password must be at least 8 characters");
      return;
    }

    setLoading(true);
    const result = await setupDatabase({
      hostname: hostname(),
      port: port(),
      databaseType: dbType(),
      databaseName: dbName(),
      dbUsername: dbUser(),
      dbPassword: dbPass(),
      adminUsername: adminUser(),
      adminPassword: adminPass(),
      adminEmail: adminEmail(),
    });
    setLoading(false);

    if (result.success) {
      navigate("/public/login");
    } else {
      setError(result.error || "Setup failed");
    }
  };

  return (
    <div>
      <h1>Universal Login - Initial Setup</h1>
      <p>Configure the primary authentication database.</p>
      <hr />

      <Show when={error()}>
        <p style={{ color: "red" }}>{error()}</p>
      </Show>
      <Show when={message()}>
        <p style={{ color: "green" }}>{message()}</p>
      </Show>

      <Show when={step() === 1}>
        <h2>Step 1: Database Connection</h2>
        <form onSubmit={(e) => { e.preventDefault(); handleTestConnection(); }}>
          <label>
            Database Type
            <br />
            <select value={dbType()} onChange={(e) => handleTypeChange(e.currentTarget.value)}>
              {DB_TYPES.map((t) => <option value={t.value}>{t.label}</option>)}
            </select>
          </label>
          <br />

          <Show when={dbType() !== "h2"}>
            <label>
              Hostname
              <br />
              <input type="text" value={hostname()} onInput={(e) => setHostname(e.currentTarget.value)} />
            </label>
            <br />
          </Show>

          <label>
            Port
            <br />
            <input type="text" value={port()} onInput={(e) => setPort(e.currentTarget.value)} />
          </label>
          <br />

          <label>
            Database Name
            <br />
            <input type="text" value={dbName()} onInput={(e) => setDbName(e.currentTarget.value)} />
          </label>
          <br />

          <Show when={dbType() !== "h2"}>
            <label>
              Database Username
              <br />
              <input type="text" value={dbUser()} onInput={(e) => setDbUser(e.currentTarget.value)} />
            </label>
            <br />
            <label>
              Database Password
              <br />
              <input type="password" value={dbPass()} onInput={(e) => setDbPass(e.currentTarget.value)} />
            </label>
            <br />
          </Show>

          <button type="submit" disabled={loading()}>
            {loading() ? "Testing..." : "Test Connection"}
          </button>
        </form>

        <Show when={connected()}>
          <br />
          <button onClick={handleNext}>Next: Create Admin User</button>
        </Show>
      </Show>

      <Show when={step() === 2}>
        <h2>Step 2: Admin Account</h2>
        <form onSubmit={handleSetup}>
          <label>
            Admin Username
            <br />
            <input type="text" value={adminUser()} onInput={(e) => setAdminUser(e.currentTarget.value)} required />
          </label>
          <br />
          <label>
            Email (optional)
            <br />
            <input type="email" value={adminEmail()} onInput={(e) => setAdminEmail(e.currentTarget.value)} />
          </label>
          <br />
          <label>
            Password
            <br />
            <input type="password" value={adminPass()} onInput={(e) => setAdminPass(e.currentTarget.value)} required minlength="8" />
          </label>
          <br />
          <label>
            Confirm Password
            <br />
            <input type="password" value={adminPassConfirm()} onInput={(e) => setAdminPassConfirm(e.currentTarget.value)} required />
          </label>
          <br />
          <button type="button" onClick={() => { setStep(1); setError(""); setMessage(""); }}>Back</button>
          {" "}
          <button type="submit" disabled={loading()}>
            {loading() ? "Setting up..." : "Complete Setup"}
          </button>
        </form>
      </Show>
    </div>
  );
}
