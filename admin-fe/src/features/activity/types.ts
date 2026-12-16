export type AuditCategoryKey =
  | "menu"
  | "branch_menu"
  | "branch"
  | "payment"
  | "auth"
  | "order"
  | "settings"
  | "table"
  | "room"
  | "subscription"
  | "account";

export type AuditRoleKey = "OWNER" | "MANAGER" | "STAFF" | "KDS" | "ADMIN";

export type AuditTimePreset = "all" | "today" | "7d" | "30d" | "custom";

export interface AuditLogChange {
  field: string;
  before: unknown;
  after: unknown;
}

export interface AuditLogItem {
  id: string;
  timestamp: string;
  actorId: string | null;
  actorName: string;
  actorEmail: string | null;
  actorRole: AuditRoleKey | string;
  category: AuditCategoryKey | string;
  action: string;
  description: string;
  ipAddress: string | null;
  targetType: string | null;
  targetId: string | null;
  targetLabel: string | null;
  branchId: string | null;
  restaurantId: string | null;
  changes: AuditLogChange[] | null;
  before: Record<string, unknown> | null;
  after: Record<string, unknown> | null;
  isDemo: boolean;
}

export interface AuditLogPagination {
  page: number;
  limit: number;
  total: number;
  totalPages: number;
}

export interface AuditLogQueryParams {
  search?: string;
  category?: string;
  role?: string;
  from?: string;
  to?: string;
  page?: number;
  limit?: number;
}

export interface AuditLogPageResult {
  items: AuditLogItem[];
  pagination: AuditLogPagination;
  totalUnfiltered: number;
  supportedCategories: string[];
  supportedRoles: string[];
  detailSupported: boolean;
}

export interface AuditDateRange {
  from: string;
  to: string;
}

export interface AuditDateRangeValidation {
  valid: boolean;
  dayCount: number;
  error?: string;
}
