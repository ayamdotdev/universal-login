export const API_BASE = import.meta.env.DEV ? "http://localhost:8080" : "";

export interface ApiResponse<T = any> {
  success: boolean;
  data?: T;
  error?: string;
}

export type AuthProvider =
  | "local"
  | "ldap"
  | "windows-ad"
  | "saml"
  | "entra-id-saml"
  | "oidc"
  | "entra-id-oidc"
  | "github"
  | "gitlab";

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
  } catch (error) {
    console.error("Token validation error:", error);
    return false;
  }
}

export async function login(
  username: string,
  password: string
): Promise<ApiResponse<{ access_token: string }>> {
  try {
    const response = await fetch(`${API_BASE}/api/public/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username, password }),
    });
    if (response.ok) {
      const data = await response.json();
      return { success: true, data };
    }
    return {
      success: false,
      error:
        response.status === 401
          ? "Invalid username or password"
          : "Login failed",
    };
  } catch (error) {
    return { success: false, error: "Network error. Please check your connection." };
  }
}

export async function loginLdap(
  username: string,
  password: string
): Promise<ApiResponse<{ access_token: string }>> {
  try {
    const response = await fetch(`${API_BASE}/api/public/auth/login/ldap`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username, password }),
    });
    if (response.ok) {
      const data = await response.json();
      return { success: true, data };
    }
    return {
      success: false,
      error:
        response.status === 401
          ? "Invalid LDAP credentials"
          : "LDAP login failed",
    };
  } catch (error) {
    return { success: false, error: "Network error. Please check your connection." };
  }
}

export function getOidcRedirectUrl(): string {
  return `${API_BASE}/oauth/authorization/generic-oauth`;
}

export function getEntraIdOidcRedirectUrl(): string {
  return `${API_BASE}/oauth/authorization/entra-id-oidc`;
}

export function getGithubRedirectUrl(): string {
  return `${API_BASE}/oauth/authorization/github`;
}

export function getGitlabRedirectUrl(): string {
  return `${API_BASE}/oauth/authorization/gitlab`;
}

export function getSamlRedirectUrl(): string {
  return `${API_BASE}/api/public/auth/saml/generic/redirect`;
}

export function getEntraIdSamlRedirectUrl(): string {
  return `${API_BASE}/api/public/auth/saml/entra-id/redirect`;
}
