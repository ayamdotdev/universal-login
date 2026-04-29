export const API_BASE = "";

export interface ApiResponse<T = any> {
  success: boolean;
  data?: T;
  error?: string;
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
  
  return fetch(`${API_BASE}${url}`, {
    ...options,
    headers,
  });
}

export async function validateToken(): Promise<boolean> {
  try {
    const response = await fetchWithAuth("/api/protected/home");
    
    if (response.status === 401) {
      // Token is invalid or expired
      localStorage.removeItem("token");
      return false;
    }
    
    if (response.ok) {
      return true;
    }
    
    // Other error
    return false;
  } catch (error) {
    console.error("Token validation error:", error);
    return false;
  }
}

export async function login(username: string, password: string): Promise<ApiResponse<{ access_token: string }>> {
  try {
    const response = await fetch("/api/public/login", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ username, password }),
    });

    if (response.ok) {
      const data = await response.json();
      return { success: true, data };
    }
    
    return { 
      success: false, 
      error: response.status === 401 
        ? "Invalid username or password" 
        : "Login failed" 
    };
  } catch (error) {
    return { 
      success: false, 
      error: "Network error. Please check your connection." 
    };
  }
}