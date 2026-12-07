export const roleLabels = {
  OWNER: "Owner",
  MANAGER: "Manager",
  STAFF: "Staff",
  KDS: "Kitchen (KDS)",
  ADMIN: "Admin",
};

export interface AdminProfile {
  id: string;
  name: string;
  email: string;
  avatar: string | null;
  role: keyof typeof roleLabels;
  restaurantId?: string | null;
  branchId?: string | null;
}

export interface AdminSession {
  accessToken: string;
  profile: AdminProfile;
}

export const apiBase = (import.meta.env.VITE_API_BASE_URL || "http://localhost:3800")
  .replace(/\/+$/, "");
const sessionKey = "dineaura.admin.accessToken";

export class InvalidAdminSessionError extends Error {}

export function readAccessToken(): string | undefined {
  try {
    return sessionStorage.getItem(sessionKey) || undefined;
  } catch {
    return undefined;
  }
}

export function storeAccessToken(accessToken?: string) {
  try {
    if (accessToken) sessionStorage.setItem(sessionKey, accessToken);
    else sessionStorage.removeItem(sessionKey);
  } catch {
    // Authentication still works in memory when browser storage is unavailable.
  }
}

export function authenticatedRequest(path: string, accessToken: string, options: Omit<RequestInit, "headers"> = {}) {
  const headers: Record<string, string> = { Authorization: `Bearer ${accessToken}` };
  if (options.body) headers["Content-Type"] = "application/json";
  return fetch(`${apiBase}${path}`, { ...options, headers });
}

export async function signIn(email: string, password: string, signal: AbortSignal): Promise<AdminSession> {
  signal.throwIfAborted();
  const login = await fetch(`${apiBase}/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email, password }),
    signal: AbortSignal.any([signal, AbortSignal.timeout(12_000)]),
  });
  if ([400, 401, 403, 404].includes(login.status)) {
    throw new Error("Thông tin đăng nhập không hợp lệ hoặc tài khoản không khả dụng.");
  }
  if (!login.ok) throw new Error("Máy chủ chưa thể xử lý đăng nhập.");

  const { accessToken } = await login.json();
  signal.throwIfAborted();
  if (typeof accessToken !== "string" || !accessToken) {
    throw new Error("Máy chủ chưa cấp phiên đăng nhập.");
  }
  return verifyAdminSession(accessToken, signal);
}

export async function verifyAdminSession(accessToken: string, signal: AbortSignal): Promise<AdminSession> {
  signal.throwIfAborted();
  const response = await authenticatedRequest("/api/users/me", accessToken, {
    signal: AbortSignal.any([signal, AbortSignal.timeout(12_000)]),
  });
  if ([401, 403, 404].includes(response.status)) throw new InvalidAdminSessionError();
  if (!response.ok) throw new Error("Không thể xác minh hồ sơ tài khoản.");
  const { data: profile } = await response.json();
  signal.throwIfAborted();
  if (!profile || typeof profile.name !== "string" || typeof profile.email !== "string"
    || typeof profile.id !== "string" || !Object.hasOwn(roleLabels, profile.role)) {
    throw new Error("Tài khoản chưa có hồ sơ quản trị hợp lệ.");
  }
  return { accessToken, profile };
}

export async function signOut(accessToken: string) {
  // Spring Boot uses stateless JWTs. The caller clears the in-memory session.
  await authenticatedRequest("/auth/logout", accessToken, {
    method: "POST",
    signal: AbortSignal.timeout(5_000),
  });
}
