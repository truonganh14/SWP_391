import { authenticatedRequest } from "@/shared/auth";
import type { AdminProfile } from "@/shared/auth";
import type {
  AuditCategoryKey,
  AuditDateRange,
  AuditDateRangeValidation,
  AuditLogChange,
  AuditLogItem,
  AuditLogPageResult,
  AuditLogQueryParams,
  AuditRoleKey,
  AuditTimePreset,
} from "./types";

export const DEFAULT_ACTIVITY_TIMEZONE = "Asia/Ho_Chi_Minh";
export const MAX_ACTIVITY_RANGE_DAYS = 366;
export const DEFAULT_ACTIVITY_PAGE_SIZE = 10;
export const ALLOWED_ACTIVITY_PAGE_SIZES = [10, 20, 50] as const;

/**
 * Backend Audit Log API is not yet implemented on branch `feature/wf2-restaurant-table`.
 * When Backend exposes `GET /api/branches/{branchId}/audit-logs`, set
 * `VITE_AUDIT_LOG_API_ENABLED=true` to activate live fetching without rewriting UI code.
 */
export const AUDIT_LOG_API_ENABLED =
  String(import.meta.env.VITE_AUDIT_LOG_API_ENABLED ?? "").toLowerCase() === "true";

export const AUDIT_CATEGORY_META: Record<
  AuditCategoryKey,
  { label: string; toneClass: string }
> = {
  menu: { label: "Thực đơn", toneClass: "act-cat-menu" },
  branch_menu: { label: "Menu chi nhánh", toneClass: "act-cat-branch-menu" },
  branch: { label: "Chi nhánh", toneClass: "act-cat-branch" },
  payment: { label: "Thanh toán", toneClass: "act-cat-payment" },
  auth: { label: "Đăng nhập", toneClass: "act-cat-auth" },
  order: { label: "Đơn hàng", toneClass: "act-cat-order" },
  settings: { label: "Cấu hình", toneClass: "act-cat-settings" },
  table: { label: "Bàn", toneClass: "act-cat-table" },
  room: { label: "Khu vực", toneClass: "act-cat-room" },
  subscription: { label: "Gói dịch vụ", toneClass: "act-cat-subscription" },
  account: { label: "Tài khoản", toneClass: "act-cat-account" },
};

export const AUDIT_ROLE_META: Record<
  AuditRoleKey,
  { label: string; badgeClass: string }
> = {
  OWNER: { label: "Owner", badgeClass: "act-role-owner" },
  MANAGER: { label: "Manager", badgeClass: "act-role-manager" },
  STAFF: { label: "Staff", badgeClass: "act-role-staff" },
  KDS: { label: "KDS", badgeClass: "act-role-staff" },
  ADMIN: { label: "Admin", badgeClass: "act-role-admin" },
};

export const AUDIT_TIME_PRESETS: readonly { value: AuditTimePreset; label: string }[] = [
  { value: "all", label: "Tất cả thời gian" },
  { value: "today", label: "Hôm nay" },
  { value: "7d", label: "7 ngày" },
  { value: "30d", label: "30 ngày" },
  { value: "custom", label: "Tùy chỉnh" },
] as const;

const SENSITIVE_KEY_PATTERN =
  /password|passwd|pwd|secret|token|authorization|cookie|apikey|api_key|privatekey|private_key|bankpin|bank_pin|casso|refresh|access_token|jwt|credential|cvv|hash/i;

const REDACTED_PLACEHOLDER = "[Đã ẩn vì bảo mật]";

export class ActivityApiError extends Error {
  constructor(
    readonly status: number,
    readonly code?: string,
    readonly serverMessage?: string,
  ) {
    super(
      status === 401
        ? "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
        : status === 403
          ? "Bạn không có quyền xem lịch sử hoạt động của chi nhánh này."
          : "Không thể tải lịch sử hoạt động.",
    );
  }
}

export function activityErrorMessage(error: unknown): string {
  if (error instanceof ActivityApiError) return error.message;
  return "Không thể tải lịch sử hoạt động.";
}

export function canAccessBranchActivity(role?: AdminProfile["role"] | string): boolean {
  return role === "OWNER" || role === "MANAGER";
}

export function getCategoryMeta(category: string): { label: string; toneClass: string } {
  const normalized = category.trim().toLowerCase() as AuditCategoryKey;
  if (Object.hasOwn(AUDIT_CATEGORY_META, normalized)) {
    return AUDIT_CATEGORY_META[normalized];
  }
  return { label: category || "Khác", toneClass: "act-cat-default" };
}

export function getRoleMeta(role: string): { label: string; badgeClass: string } {
  const normalized = role.trim().toUpperCase() as AuditRoleKey;
  if (Object.hasOwn(AUDIT_ROLE_META, normalized)) {
    return AUDIT_ROLE_META[normalized];
  }
  return { label: role || "Không rõ", badgeClass: "act-role-staff" };
}

export function resolveActivityTimezone(timezone?: string | null): string {
  const candidate = timezone?.trim();
  if (!candidate) return DEFAULT_ACTIVITY_TIMEZONE;
  try {
    new Intl.DateTimeFormat("vi-VN", { timeZone: candidate }).format(new Date());
    return candidate;
  } catch {
    return DEFAULT_ACTIVITY_TIMEZONE;
  }
}

function formatDateInTimezone(date: Date, timezone: string): string {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: timezone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(date);
  const year = parts.find((p) => p.type === "year")?.value ?? "1970";
  const month = parts.find((p) => p.type === "month")?.value ?? "01";
  const day = parts.find((p) => p.type === "day")?.value ?? "01";
  return `${year}-${month}-${day}`;
}

function shiftIsoDate(isoDate: string, deltaDays: number): string {
  const [y, m, d] = isoDate.split("-").map(Number);
  const utc = new Date(Date.UTC(y, (m || 1) - 1, (d || 1) + deltaDays));
  const year = String(utc.getUTCFullYear()).padStart(4, "0");
  const month = String(utc.getUTCMonth() + 1).padStart(2, "0");
  const day = String(utc.getUTCDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

export function computeActivityDateRange(
  preset: Exclude<AuditTimePreset, "all" | "custom">,
  timezone?: string | null,
  now: Date = new Date(),
): AuditDateRange {
  const tz = resolveActivityTimezone(timezone);
  const today = formatDateInTimezone(now, tz);
  if (preset === "today") return { from: today, to: today };
  if (preset === "7d") return { from: shiftIsoDate(today, -6), to: today };
  return { from: shiftIsoDate(today, -29), to: today };
}

export function validateActivityDateRange(from: string, to: string): AuditDateRangeValidation {
  const isoPattern = /^\d{4}-\d{2}-\d{2}$/;
  if (!isoPattern.test(from) || !isoPattern.test(to)) {
    return { valid: false, dayCount: 0, error: "Vui lòng chọn đầy đủ ngày bắt đầu và ngày kết thúc." };
  }
  const fromMs = Date.parse(`${from}T00:00:00Z`);
  const toMs = Date.parse(`${to}T00:00:00Z`);
  if (!Number.isFinite(fromMs) || !Number.isFinite(toMs)) {
    return { valid: false, dayCount: 0, error: "Khoảng thời gian không hợp lệ." };
  }
  if (fromMs > toMs) {
    return { valid: false, dayCount: 0, error: "Ngày bắt đầu không được lớn hơn ngày kết thúc." };
  }
  const dayCount = Math.floor((toMs - fromMs) / 86_400_000) + 1;
  if (dayCount > MAX_ACTIVITY_RANGE_DAYS) {
    return {
      valid: false,
      dayCount,
      error: `Khoảng thời gian tối đa là ${MAX_ACTIVITY_RANGE_DAYS} ngày.`,
    };
  }
  return { valid: true, dayCount };
}

export function formatAuditTimestamp(iso?: string | null, timezone?: string | null): string {
  if (!iso || typeof iso !== "string") return "—";
  const parsed = new Date(iso);
  if (Number.isNaN(parsed.getTime())) return "—";
  const tz = resolveActivityTimezone(timezone);
  return new Intl.DateTimeFormat("vi-VN", {
    timeZone: tz,
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
    hour12: false,
  }).format(parsed);
}

export function formatIpAddress(ip?: string | null): string {
  if (!ip || typeof ip !== "string") return "—";
  const trimmed = ip.trim();
  return trimmed || "—";
}

export function isSensitiveKey(key: string): boolean {
  return SENSITIVE_KEY_PATTERN.test(key);
}

export function sanitizeAuditValue(value: unknown, depth = 0): unknown {
  if (value === null || value === undefined) return value;
  if (depth > 6) return "[Giới hạn hiển thị]";
  if (Array.isArray(value)) {
    return value.map((item) => sanitizeAuditValue(item, depth + 1));
  }
  if (typeof value === "object") {
    const out: Record<string, unknown> = {};
    for (const [key, entry] of Object.entries(value as Record<string, unknown>)) {
      out[key] = isSensitiveKey(key) ? REDACTED_PLACEHOLDER : sanitizeAuditValue(entry, depth + 1);
    }
    return out;
  }
  return value;
}

export function sanitizeAuditSnapshot(
  snapshot: unknown,
): Record<string, unknown> | null {
  if (!snapshot || typeof snapshot !== "object" || Array.isArray(snapshot)) return null;
  const cleaned = sanitizeAuditValue(snapshot) as Record<string, unknown>;
  return Object.keys(cleaned).length > 0 ? cleaned : null;
}

export function sanitizeAuditChanges(rawChanges: unknown): AuditLogChange[] | null {
  if (!Array.isArray(rawChanges) || rawChanges.length === 0) return null;
  const cleaned: AuditLogChange[] = [];
  for (const entry of rawChanges) {
    if (!entry || typeof entry !== "object") continue;
    const record = entry as Record<string, unknown>;
    const field = typeof record.field === "string" ? record.field.trim() : "";
    if (!field) continue;
    if (isSensitiveKey(field)) {
      cleaned.push({
        field,
        before: REDACTED_PLACEHOLDER,
        after: REDACTED_PLACEHOLDER,
      });
    } else {
      cleaned.push({
        field,
        before: sanitizeAuditValue(record.before),
        after: sanitizeAuditValue(record.after),
      });
    }
  }
  return cleaned.length > 0 ? cleaned : null;
}

export function formatChangeValue(value: unknown): string {
  if (value === null || value === undefined) return "—";
  if (typeof value === "boolean") return value ? "Có" : "Không";
  if (typeof value === "number" || typeof value === "string") return String(value);
  try {
    return JSON.stringify(value);
  } catch {
    return String(value);
  }
}

export function buildAuditLogQueryString(params: AuditLogQueryParams): string {
  const query = new URLSearchParams();
  const page = params.page && params.page >= 1 ? Math.floor(params.page) : 1;
  const limit = ALLOWED_ACTIVITY_PAGE_SIZES.includes(
    params.limit as (typeof ALLOWED_ACTIVITY_PAGE_SIZES)[number],
  )
    ? (params.limit as number)
    : DEFAULT_ACTIVITY_PAGE_SIZE;
  query.set("page", String(page));
  query.set("limit", String(limit));

  const search = params.search?.trim();
  if (search) query.set("search", search);
  if (params.category && params.category !== "ALL") query.set("category", params.category);
  if (params.role && params.role !== "ALL") query.set("role", params.role);
  if (params.from) query.set("from", params.from);
  if (params.to) query.set("to", params.to);

  return query.toString();
}

function asNullableString(value: unknown): string | null {
  return typeof value === "string" && value.trim() ? value.trim() : null;
}

export function normalizeAuditLogItem(
  raw: unknown,
  expectedBranchId?: string,
  expectedRestaurantId?: string,
): AuditLogItem | null {
  if (!raw || typeof raw !== "object") return null;
  const record = raw as Record<string, unknown>;
  const id = asNullableString(record.id) ?? asNullableString(record._id);
  const timestamp = asNullableString(record.timestamp) ?? asNullableString(record.createdAt);
  if (!id || !timestamp) return null;

  const branchId = asNullableString(record.branchId);
  const restaurantId = asNullableString(record.restaurantId);

  // Tenant & Branch Isolation defense-in-depth
  if (expectedBranchId && branchId && branchId !== expectedBranchId) return null;
  if (expectedRestaurantId && restaurantId && restaurantId !== expectedRestaurantId) return null;

  const actor = record.actor && typeof record.actor === "object"
    ? (record.actor as Record<string, unknown>)
    : null;

  const actorName =
    asNullableString(record.actorName)
    ?? asNullableString(actor?.name)
    ?? asNullableString(actor?.fullName)
    ?? asNullableString(record.actorEmail)
    ?? asNullableString(actor?.email)
    ?? "Hệ thống";
  const actorEmail = asNullableString(record.actorEmail) ?? asNullableString(actor?.email);
  const actorId = asNullableString(record.actorId) ?? asNullableString(actor?.id);
  const actorRole =
    asNullableString(record.actorRole)
    ?? asNullableString(actor?.role)
    ?? "STAFF";

  const category = asNullableString(record.category) ?? "settings";
  const action = asNullableString(record.action) ?? "";
  const description = asNullableString(record.description) ?? action;
  const ipAddress = asNullableString(record.ipAddress) ?? asNullableString(record.ip);

  const target = record.target && typeof record.target === "object"
    ? (record.target as Record<string, unknown>)
    : null;

  return {
    id,
    timestamp,
    actorId,
    actorName,
    actorEmail,
    actorRole: actorRole.toUpperCase(),
    category: category.toLowerCase(),
    action,
    description,
    ipAddress,
    targetType: asNullableString(record.targetType) ?? asNullableString(target?.type),
    targetId: asNullableString(record.targetId) ?? asNullableString(target?.id),
    targetLabel: asNullableString(record.targetLabel) ?? asNullableString(target?.label),
    branchId,
    restaurantId,
    changes: sanitizeAuditChanges(record.changes),
    before: sanitizeAuditSnapshot(record.before),
    after: sanitizeAuditSnapshot(record.after),
  };
}

async function auditGetRequest<T>(
  token: string,
  signal: AbortSignal,
  path: string,
): Promise<T> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(12_000)]);
  const response = await authenticatedRequest(path, token, {
    method: "GET",
    signal: requestSignal,
  });
  const payload = await response.json().catch(() => {
    requestSignal.throwIfAborted();
    return null;
  });
  if (!response.ok || payload?.success !== true || !Object.hasOwn(payload, "data")) {
    throw new ActivityApiError(
      response.ok ? 502 : response.status,
      typeof payload?.errorCode === "string" ? payload.errorCode : undefined,
      typeof payload?.message === "string" ? payload.message : undefined,
    );
  }
  return payload.data as T;
}

/**
 * Strictly read-only Audit Log service (GET only — no edit or delete methods).
 */
export const activityService = Object.freeze({
  async listBranchActivity(
    token: string,
    signal: AbortSignal,
    branchId: string,
    params: AuditLogQueryParams = {},
    expectedRestaurantId?: string,
  ): Promise<AuditLogPageResult> {
    const queryString = buildAuditLogQueryString(params);
    const data = await auditGetRequest<Record<string, unknown>>(
      token,
      signal,
      `/api/branches/${encodeURIComponent(branchId)}/audit-logs?${queryString}`,
    );

    const rawItems = Array.isArray(data?.items)
      ? data.items
      : Array.isArray(data?.content)
        ? data.content
        : [];

    const items = rawItems
      .map((entry) => normalizeAuditLogItem(entry, branchId, expectedRestaurantId))
      .filter((entry): entry is AuditLogItem => entry !== null);

    const rawPagination = (data?.pagination && typeof data.pagination === "object"
      ? (data.pagination as Record<string, unknown>)
      : data) as Record<string, unknown>;

    const page = Number(rawPagination?.page) || params.page || 1;
    const limit = Number(rawPagination?.limit) || params.limit || DEFAULT_ACTIVITY_PAGE_SIZE;
    const total = Number.isFinite(Number(rawPagination?.total))
      ? Math.max(0, Number(rawPagination.total))
      : items.length;
    const totalPages = Number.isFinite(Number(rawPagination?.totalPages)) && Number(rawPagination.totalPages) >= 1
      ? Number(rawPagination.totalPages)
      : Math.max(1, Math.ceil(total / limit));

    const totalUnfiltered = Number.isFinite(Number(data?.totalUnfiltered))
      ? Math.max(total, Number(data.totalUnfiltered))
      : total;

    const supportedCategories = Array.isArray(data?.supportedCategories)
      ? data.supportedCategories.filter((c): c is string => typeof c === "string" && c.trim().length > 0)
      : [];

    const supportedRoles = Array.isArray(data?.supportedRoles)
      ? data.supportedRoles.filter((r): r is string => typeof r === "string" && r.trim().length > 0)
      : [];

    const detailSupported = data?.detailSupported !== false;

    return {
      items,
      pagination: { page, limit, total, totalPages },
      totalUnfiltered,
      supportedCategories,
      supportedRoles,
      detailSupported,
    };
  },

  async getBranchActivityDetail(
    token: string,
    signal: AbortSignal,
    branchId: string,
    logId: string,
    expectedRestaurantId?: string,
  ): Promise<AuditLogItem> {
    const data = await auditGetRequest<unknown>(
      token,
      signal,
      `/api/branches/${encodeURIComponent(branchId)}/audit-logs/${encodeURIComponent(logId)}`,
    );
    const normalized = normalizeAuditLogItem(data, branchId, expectedRestaurantId);
    if (!normalized) {
      throw new ActivityApiError(502, "INVALID_AUDIT_LOG_DETAIL");
    }
    return normalized;
  },
});
