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

type HttpRequestOptions = Omit<RequestInit, "headers"> & { json?: unknown };
type ApiErrorBody = { errorCode?: string; message?: string };

export interface ApiPayload<T> {
  data: T;
  pagination?: unknown;
  total?: unknown;
  message?: string;
}

function withTimeout(milliseconds: number, signal?: AbortSignal) {
  const timeout = AbortSignal.timeout(milliseconds);
  return signal ? AbortSignal.any([signal, timeout]) : timeout;
}

function httpRequest(path: string, token?: string, { json, ...options }: HttpRequestOptions = {}) {
  const headers: Record<string, string> = {};
  if (token !== undefined) headers.Authorization = `Bearer ${token}`;
  if (json !== undefined) {
    options.body = JSON.stringify(json);
    headers["Content-Type"] = "application/json";
  } else if (options.body) {
    headers["Content-Type"] = "application/json";
  }
  return fetch(`${apiBase}${path}`, { ...options, headers });
}

export function authenticatedRequest(path: string, accessToken: string, options: HttpRequestOptions = {}) {
  return httpRequest(path, accessToken, options);
}

async function readOptionalJson<T>(response: Response, signal?: AbortSignal): Promise<T | null> {
  try {
    return await response.json();
  } catch {
    signal?.throwIfAborted();
    return null;
  }
}

export async function requestPayload<T>(
  path: string, token: string, signal: AbortSignal,
  ErrorType: new (status: number, code?: string, message?: string) => Error,
  method: string, body?: unknown,
): Promise<ApiPayload<T>> {
  const requestSignal = withTimeout(12_000, signal);
  const response = await authenticatedRequest(path, token, { method, signal: requestSignal, json: body });
  const payload = await readOptionalJson<ApiErrorBody & {
    success?: boolean; data: T; pagination?: unknown; total?: unknown;
  }>(response, requestSignal);
  if (!response.ok || payload?.success !== true || !Object.hasOwn(payload, "data")) {
    throw new ErrorType(
      response.ok ? 502 : response.status,
      payload?.errorCode,
      typeof payload?.message === "string" ? payload.message : undefined,
    );
  }
  return payload;
}

export async function requestEnvelope<T>(
  path: string, token: string, signal: AbortSignal,
  ErrorType: new (status: number, code?: string, message?: string) => Error,
  method: string, body?: unknown,
): Promise<T> {
  return (await requestPayload<T>(path, token, signal, ErrorType, method, body)).data;
}

export class InvalidAdminSessionError extends Error {}

/** Loi tu API: errorCode cua backend + thong bao tieng Viet co dau de hien thi. */
export class AuthError extends Error {
  constructor(message: string, readonly code?: string, readonly status?: number) {
    super(message);
  }
}

// Backend tra message khong dau; frontend hien thong bao co dau theo errorCode.
const authMessages: Record<string, (server: string) => string> = {
  INVALID_CREDENTIALS: (m) => "Email hoặc mật khẩu không đúng." + count(m, /Con (\d+) lan/, " Còn {n} lần thử trước khi tài khoản bị khoá tạm."),
  ACCOUNT_TEMPORARILY_LOCKED: (m) => "Tài khoản tạm bị khoá vì nhập sai mật khẩu nhiều lần." + count(m, /sau (\d+) phut/, " Thử lại sau {n} phút."),
  ACCOUNT_NOT_VERIFIED: () => "Tài khoản chưa xác thực email.",
  ACCOUNT_BANNED: () => "Tài khoản đã bị khoá. Vui lòng liên hệ quản trị viên.",
  EMAIL_EXISTS: () => "Email này đã được sử dụng.",
  EMAIL_NOT_VERIFIED: () => "Email đã đăng ký nhưng chưa xác thực. Mã OTP mới đã được gửi tới email này.",
  INVALID_OTP: () => "Mã OTP không đúng.",
  CAPTCHA_REQUIRED: () => "Bạn đã nhập sai OTP nhiều lần. Hãy nhập mã captcha trong ảnh rồi thử lại.",
  CAPTCHA_INVALID: () => "Captcha không đúng hoặc đã hết hạn. Hãy nhập captcha mới.",
  OTP_EXPIRED: () => "Mã OTP đã hết hạn. Hãy yêu cầu mã mới.",
  OTP_TOO_MANY_ATTEMPTS: () => "Nhập sai quá nhiều lần. Hãy yêu cầu mã mới.",
  OTP_RESEND_TOO_SOON: (m) => "Bạn vừa yêu cầu mã OTP." + count(m, /sau (\d+) giay/, " Thử lại sau {n} giây."),
  OTP_LIMIT_REACHED: () => "Bạn đã yêu cầu mã OTP quá nhiều lần. Thử lại sau.",
  TOO_MANY_REQUESTS: (m) => "Bạn thao tác quá nhanh." + count(m, /sau (\d+) giay/, " Thử lại sau {n} giây."),
  INCORRECT_PASSWORD: () => "Mật khẩu hiện tại không đúng.",
  SAME_PASSWORD: () => "Mật khẩu mới phải khác mật khẩu hiện tại.",
  EMAIL_SEND_FAILED: () => "Không gửi được email. Vui lòng thử lại sau.",
  VALIDATION_ERROR: () => "Dữ liệu chưa hợp lệ. Mật khẩu cần 8-72 ký tự, có cả chữ và số.",
  RESTAURANT_INACTIVE: () => "Nhà hàng đang bị khoá. Vui lòng liên hệ quản trị viên.",
  SUBSCRIPTION_EXPIRED: () => "Gói dịch vụ đã hết hạn. Vui lòng liên hệ quản trị viên để gia hạn.",
  PLAN_FEATURE_NOT_INCLUDED: () => "Gói hiện tại không có tính năng này.",
  FORBIDDEN: () => "Bạn không có quyền thực hiện thao tác này.",
  NOT_LOGGED_IN: () => "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
  TOKEN_REVOKED: () => "Phiên đăng nhập đã kết thúc. Vui lòng đăng nhập lại.",
};

function count(message: string, pattern: RegExp, template: string) {
  const match = pattern.exec(message);
  return match ? template.replace("{n}", match[1]) : "";
}

export function authErrorMessage(code: string | undefined, serverMessage = "", fallback = "Có lỗi xảy ra. Vui lòng thử lại.") {
  const format = code ? authMessages[code] : undefined;
  return format ? format(serverMessage) : fallback;
}

/** Doc body loi {errorCode, message} (neu co) thanh AuthError. */
export async function toAuthError(response: Response, fallback: string) {
  const body = await readOptionalJson<ApiErrorBody>(response);
  const code = typeof body?.errorCode === "string" ? body.errorCode : undefined;
  const message = typeof body?.message === "string" ? body.message : "";
  return new AuthError(authErrorMessage(code, message, fallback), code, response.status);
}

/** Goi API JSON. token rong = API cong khai (/auth/...). Tra ve body; loi thi nem AuthError. */
export async function apiJson<T = unknown>(path: string, token?: string, options: { method?: string; body?: unknown; signal?: AbortSignal } = {}): Promise<T> {
  const response = await httpRequest(path, token || undefined, {
    method: options.method ?? (options.body === undefined ? "GET" : "POST"),
    json: options.body,
    signal: options.signal ?? withTimeout(15_000),
  });
  if (!response.ok) throw await toAuthError(response, "Máy chủ chưa xử lý được yêu cầu. Vui lòng thử lại.");
  return (response.status === 204 ? null : await response.json()) as T;
}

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

export async function signIn(email: string, password: string, signal: AbortSignal): Promise<AdminSession> {
  signal.throwIfAborted();
  const login = await httpRequest("/auth/login", undefined, {
    method: "POST",
    json: { email, password },
    signal: withTimeout(12_000, signal),
  });
  if (!login.ok) {
    throw await toAuthError(login, [400, 401, 403, 404].includes(login.status)
      ? "Thông tin đăng nhập không hợp lệ hoặc tài khoản không khả dụng."
      : "Máy chủ chưa thể xử lý đăng nhập.");
  }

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
    signal: withTimeout(12_000, signal),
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
    signal: withTimeout(5_000),
  });
}
