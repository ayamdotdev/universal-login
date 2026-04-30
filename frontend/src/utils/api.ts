export const API_BASE = import.meta.env.DEV ? "http://localhost:8080" : "";

export interface ApiResponse<T = any> {
  success: boolean;
  data?: T;
  error?: string;
}

export interface AuthConfigResponse {
  id: number;
  name: string;
  type: string;
  enabled: boolean;
  configJson?: string;
  config?: Record<string, any>;
  createdAt?: string;
  updatedAt?: string;
}

export interface AuthProviderInfo {
  id: number;
  name: string;
  type: string;
  config: Record<string, any>;
}

export async function fetchWithAuth(
  url: string,
  options: RequestInit = {}
): Promise<Response> {
  const token = localStorage.getItem("token");
  const headers = new Headers(options.headers || {});
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }
  return fetch(`${API_BASE}${url}`, { ...options, headers });
}

export async function validateToken(): Promise<boolean> {
  try {
    const response = await fetchWithAuth("/api/protected/home");
    if (response.status === 401) {
      localStorage.removeItem("token");
      return false;
    }
    return response.ok;
  } catch {
    return false;
  }
}

export async function getProviders(): Promise<AuthProviderInfo[]> {
  try {
    const res = await fetch(`${API_BASE}/api/public/auth/providers`);
    if (res.ok) return await res.json();
    return [];
  } catch {
    return [];
  }
}

export async function register(username: string, password: string, email: string, configId: number | null = null): Promise<ApiResponse> {
  try {
    const body: Record<string, string> = { username, password, email: email || "" };
    if (configId != null) body.config_id = String(configId);
    const res = await fetch(`${API_BASE}/api/public/auth/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
    const data = await res.json();
    if (res.ok) return { success: true, data };
    return { success: false, error: data.error || "Registration failed" };
  } catch {
    return { success: false, error: "Network error" };
  }
}

export async function loginWithConfig(
  configId: number,
  username: string,
  password: string
): Promise<ApiResponse<{ access_token?: string; mfa_required?: boolean; mfa_session_id?: string }>> {
  try {
    const response = await fetch(`${API_BASE}/api/public/auth/login/${configId}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username, password }),
    });
    const data = await response.json();
    if (response.ok) return { success: true, data };
    return { success: false, error: data.error || "Login failed" };
  } catch {
    return { success: false, error: "Network error" };
  }
}

export async function verifyMfa(mfaSessionId: string, code: string): Promise<ApiResponse<{ access_token: string }>> {
  try {
    const res = await fetch(`${API_BASE}/api/public/auth/mfa/verify`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ mfa_session_id: mfaSessionId, code }),
    });
    const data = await res.json();
    if (res.ok) return { success: true, data };
    return { success: false, error: data.error || "MFA verification failed" };
  } catch {
    return { success: false, error: "Network error" };
  }
}

export async function mfaSetup(): Promise<ApiResponse<{ secret: string; otpauth_url: string }>> {
  try {
    const res = await fetchWithAuth("/api/protected/mfa/setup");
    const data = await res.json();
    if (res.ok) return { success: true, data };
    return { success: false, error: data.error || "MFA setup failed" };
  } catch {
    return { success: false, error: "Network error" };
  }
}

export async function mfaVerifySetup(code: string): Promise<ApiResponse> {
  try {
    const res = await fetchWithAuth("/api/protected/mfa/verify-setup", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ code }),
    });
    const data = await res.json();
    if (res.ok) return { success: true, data };
    return { success: false, error: data.error || "Verification failed" };
  } catch {
    return { success: false, error: "Network error" };
  }
}

export async function getRedirectUrl(configId: number): Promise<string | null> {
  try {
    const res = await fetch(`${API_BASE}/api/public/auth/redirect/${configId}`);
    if (res.ok) {
      const data = await res.json();
      return data.redirectUrl ? `${API_BASE}${data.redirectUrl}` : null;
    }
    return null;
  } catch {
    return null;
  }
}

export async function listAuthConfigs(): Promise<AuthConfigResponse[]> {
  const res = await fetchWithAuth("/api/protected/auth-config");
  return res.ok ? await res.json() : [];
}

export async function createAuthConfig(config: Partial<AuthConfigResponse>): Promise<AuthConfigResponse | null> {
  const res = await fetchWithAuth("/api/protected/auth-config", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(config),
  });
  return res.ok ? await res.json() : null;
}

export async function updateAuthConfig(id: number, config: Partial<AuthConfigResponse>): Promise<AuthConfigResponse | null> {
  const res = await fetchWithAuth(`/api/protected/auth-config/${id}`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(config),
  });
  return res.ok ? await res.json() : null;
}

export async function deleteAuthConfig(id: number): Promise<boolean> {
  const res = await fetchWithAuth(`/api/protected/auth-config/${id}`, { method: "DELETE" });
  return res.ok;
}

export async function getSetupStatus(): Promise<boolean> {
  try {
    const res = await fetch(`${API_BASE}/api/public/setup/status`);
    if (res.ok) {
      const data = await res.json();
      return data.needed === true;
    }
    return false;
  } catch {
    return false;
  }
}

export async function setupDatabase(config: {
  hostname: string;
  port: string;
  databaseType: string;
  databaseName: string;
  dbUsername: string;
  dbPassword: string;
  adminUsername: string;
  adminPassword: string;
  adminEmail: string;
}): Promise<ApiResponse> {
  try {
    const res = await fetch(`${API_BASE}/api/public/setup/database`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(config),
    });
    const data = await res.json();
    if (res.ok) return { success: true, data };
    return { success: false, error: data.error || "Setup failed" };
  } catch {
    return { success: false, error: "Network error" };
  }
}

export async function testConnection(config: {
  hostname: string;
  port: string;
  databaseType: string;
  databaseName: string;
  dbUsername: string;
  dbPassword: string;
}): Promise<ApiResponse<{ connected: boolean; error?: string }>> {
  try {
    const res = await fetch(`${API_BASE}/api/public/setup/test-connection`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(config),
    });
    const data = await res.json();
    return { success: true, data };
  } catch {
    return { success: false, error: "Network error" };
  }
}
