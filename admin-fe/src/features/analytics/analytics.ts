import type { AdminProfile } from "@/shared/auth";
import { BranchApiError, branchListPath } from "@/features/branches/branch";
import type { Branch } from "@/features/branches/branch";
import { tableStatusService } from "@/features/tables/tableStatus";
import type { TableStatusSnapshot } from "@/features/tables/tableStatus";

export type AnalyticsScope = "chain" | "branch";
export type AnalyticsPreset = "7d" | "30d" | "this_month" | "custom";
export type AnalyticsGroupBy = "day" | "week" | "month";
export type SectionStatus = "loading" | "ready" | "empty" | "pending_backend" | "error";

export interface DateRange {
  from: string; // YYYY-MM-DD
  to: string;   // YYYY-MM-DD
}

export interface DateRangeValidation {
  valid: boolean;
  dayCount: number;
  error?: string;
}

export interface BranchOverviewSummary {
  totalBranches: number;
  activeBranches: number;
  inactiveBranches: number;
}

export interface LiveTableOperationsSummary {
  totalTables: number;
  occupiedTables: number;
  availableTables: number;
  unavailableTables: number;
  disabledTables: number;
  totalSeats: number | null;
  hasCompleteSeatData: boolean;
  occupancyRate: number | null;
  activeSessionsCount: number;
  latestSnapshotAt: string | null;
}

export interface BranchSnapshotResult {
  branchId: string;
  snapshot?: TableStatusSnapshot;
  error?: unknown;
}

export interface RevenueSeriesPoint {
  key: string;
  label: string;
  revenue: number;
  orders: number;
  previousRevenue?: number | null;
}

export interface RevenueTrendData {
  totalRevenue: number;
  paidOrders: number;
  averageOrderValue: number;
  previousPeriodRevenue: number | null;
  changePercent: number | null;
  points: RevenueSeriesPoint[];
}

export interface TopSellingItem {
  itemId: string;
  name: string;
  quantity: number;
  revenue: number;
}

export interface CellPaymentDetail {
  id: string;
  paidAt: string;
  tableName: string;
  branchName: string;
  paymentMethod: "CASH" | "TRANSFER" | string;
  amount: number;
  cashierName: string | null;
  transferReference: string | null;
}

export interface HeatmapCell {
  dayIndex: number; // 0 = Mon .. 6 = Sun
  hour: number;     // 0..23
  revenue: number;
  orders: number;
  payments?: CellPaymentDetail[];
}

export interface HeatmapData {
  timezone: string;
  peakLabel: string | null;
  peakRevenue: number;
  maxRevenue: number;
  cells: HeatmapCell[];
}

export interface TableDurationBucket {
  label: string;
  sessions: number;
}

export interface HistoricalTableOperations {
  servedSessions: number;
  tableTurnover: number;
  averageDurationMinutes: number;
  durationBuckets: TableDurationBucket[];
}

export interface PaymentMixData {
  totalCollected: number;
  cashAmount: number;
  transferAmount: number;
  cashPercent: number;
  transferPercent: number;
}

export interface BranchComparisonItem {
  branchId: string;
  branchName: string;
  isActive: boolean;
  revenue: number | null;
  sharePercent: number | null;
  orders: number | null;
  totalTables: number | null;
  occupiedTables: number | null;
  color: string;
}

export const DEFAULT_TIMEZONE = "Asia/Ho_Chi_Minh";
export const DEFAULT_CURRENCY = "VND";

export const ANALYTICS_PRESETS: readonly { key: Exclude<AnalyticsPreset, "custom">; label: string }[] = [
  { key: "7d", label: "7 ngày" },
  { key: "30d", label: "30 ngày" },
  { key: "this_month", label: "Tháng này" },
] as const;

export const ANALYTICS_GROUP_OPTIONS: readonly { key: AnalyticsGroupBy; label: string }[] = [
  { key: "day", label: "Theo ngày" },
  { key: "week", label: "Theo tuần" },
  { key: "month", label: "Theo tháng" },
] as const;

export const HEATMAP_DAYS = ["T2", "T3", "T4", "T5", "T6", "T7", "CN"] as const;
export const HEATMAP_HOURS = [8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22] as const;

export const BRANCH_CHART_COLORS = [
  "#C14618",
  "#E5853E",
  "#2F7D57",
  "#3E6EA6",
  "#8C52A3",
  "#C4962C",
  "#2E8B8B",
  "#B84A6A",
] as const;

export function chainAnalyticsPath(dashboardPath: string): string {
  return dashboardPath !== "/dashboard" ? `${dashboardPath}/analytics` : "/analytics";
}

export function branchAnalyticsPath(dashboardPath: string, branchId: string): string {
  return `${branchListPath(dashboardPath)}/${encodeURIComponent(branchId)}/analytics`;
}

export function canAccessAnalytics(
  role: AdminProfile["role"] | undefined,
  scope: AnalyticsScope,
  allowedRights?: readonly string[] | null,
): boolean {
  if (!role) return false;
  if (Array.isArray(allowedRights) && !allowedRights.includes("manage_report")) {
    return false;
  }
  if (scope === "chain") return role === "OWNER";
  return role === "OWNER" || role === "MANAGER";
}

export function resolveTimezone(timezone?: string | null): string {
  const candidate = timezone?.trim();
  if (!candidate) return DEFAULT_TIMEZONE;
  try {
    new Intl.DateTimeFormat("en-CA", { timeZone: candidate }).format(new Date());
    return candidate;
  } catch {
    return DEFAULT_TIMEZONE;
  }
}

export function todayInTimezone(timezone: string, now: Date = new Date()): string {
  const tz = resolveTimezone(timezone);
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: tz,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(now);
  const year = parts.find((part) => part.type === "year")?.value ?? "2026";
  const month = parts.find((part) => part.type === "month")?.value ?? "01";
  const day = parts.find((part) => part.type === "day")?.value ?? "01";
  return `${year}-${month}-${day}`;
}

function parseIsoDateUtc(isoDate: string): Date | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(isoDate)) return null;
  const [y, m, d] = isoDate.split("-").map(Number);
  const date = new Date(Date.UTC(y, m - 1, d));
  if (
    date.getUTCFullYear() !== y
    || date.getUTCMonth() !== m - 1
    || date.getUTCDate() !== d
  ) {
    return null;
  }
  return date;
}

function formatUtcIsoDate(date: Date): string {
  const y = String(date.getUTCFullYear()).padStart(4, "0");
  const m = String(date.getUTCMonth() + 1).padStart(2, "0");
  const d = String(date.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function shiftIsoDate(isoDate: string, deltaDays: number): string {
  const parsed = parseIsoDateUtc(isoDate);
  if (!parsed) return isoDate;
  parsed.setUTCDate(parsed.getUTCDate() + deltaDays);
  return formatUtcIsoDate(parsed);
}

export function computePresetDateRange(
  preset: Exclude<AnalyticsPreset, "custom">,
  timezone: string,
  now: Date = new Date(),
): DateRange {
  const today = todayInTimezone(timezone, now);
  if (preset === "7d") {
    return { from: shiftIsoDate(today, -6), to: today };
  }
  if (preset === "30d") {
    return { from: shiftIsoDate(today, -29), to: today };
  }
  return { from: `${today.slice(0, 8)}01`, to: today };
}

export function validateDateRange(from: string, to: string): DateRangeValidation {
  const start = parseIsoDateUtc(from);
  const end = parseIsoDateUtc(to);
  if (!start || !end) {
    return { valid: false, dayCount: 0, error: "Khoảng ngày không hợp lệ. Vui lòng chọn đúng định dạng ngày." };
  }
  const diffDays = Math.round((end.getTime() - start.getTime()) / 86_400_000) + 1;
  if (diffDays <= 0) {
    return { valid: false, dayCount: 0, error: "Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc." };
  }
  if (diffDays > 366) {
    return { valid: false, dayCount: diffDays, error: "Khoảng thời gian báo cáo tối đa là 366 ngày." };
  }
  return { valid: true, dayCount: diffDays };
}

export function computePreviousDateRange(from: string, to: string): DateRange | null {
  const validation = validateDateRange(from, to);
  if (!validation.valid) return null;
  const previousTo = shiftIsoDate(from, -1);
  const previousFrom = shiftIsoDate(previousTo, -(validation.dayCount - 1));
  return { from: previousFrom, to: previousTo };
}

export function formatDisplayDate(isoDate: string): string {
  const parsed = parseIsoDateUtc(isoDate);
  if (!parsed) return isoDate;
  const d = String(parsed.getUTCDate()).padStart(2, "0");
  const m = String(parsed.getUTCMonth() + 1).padStart(2, "0");
  const y = String(parsed.getUTCFullYear());
  return `${d}/${m}/${y}`;
}

export function formatCurrency(amount: number | null | undefined, currency: string = DEFAULT_CURRENCY): string {
  if (typeof amount !== "number" || !Number.isFinite(amount)) return "—";
  const normalized = (currency || DEFAULT_CURRENCY).trim().toUpperCase();
  try {
    return new Intl.NumberFormat("vi-VN", {
      style: "currency",
      currency: normalized,
      maximumFractionDigits: normalized === "VND" ? 0 : 2,
    }).format(amount);
  } catch {
    return `${new Intl.NumberFormat("vi-VN").format(amount)} ${normalized}`;
  }
}

export function formatPercentDelta(delta: number | null | undefined): string {
  if (typeof delta !== "number" || !Number.isFinite(delta)) return "—";
  const rounded = Math.round(delta * 10) / 10;
  const sign = rounded > 0 ? "+" : "";
  return `${sign}${rounded.toLocaleString("vi-VN", { minimumFractionDigits: 0, maximumFractionDigits: 1 })}%`;
}

export function summarizeBranches(branches: readonly Branch<unknown>[]): BranchOverviewSummary {
  const visible = branches.filter((branch) => branch.isDeleted !== true);
  const activeBranches = visible.filter((branch) => branch.isActive === true).length;
  return {
    totalBranches: visible.length,
    activeBranches,
    inactiveBranches: visible.length - activeBranches,
  };
}

export function summarizeTableSnapshots(snapshots: readonly TableStatusSnapshot[]): LiveTableOperationsSummary {
  let totalTables = 0;
  let occupiedTables = 0;
  let availableTables = 0;
  let unavailableTables = 0;
  let disabledTables = 0;
  let seatSum = 0;
  let seatCount = 0;
  let completeSeats = true;
  let activeSessionsCount = 0;
  let latestSnapshotAt: string | null = null;

  for (const snapshot of snapshots) {
    totalTables += snapshot.summary.totalTables;
    occupiedTables += snapshot.summary.occupied;
    availableTables += snapshot.summary.available;
    unavailableTables += snapshot.summary.unavailable;
    disabledTables += snapshot.summary.disabled;

    if (snapshot.snapshotAt && (!latestSnapshotAt || snapshot.snapshotAt > latestSnapshotAt)) {
      latestSnapshotAt = snapshot.snapshotAt;
    }

    for (const table of snapshot.tables) {
      if (table.guestSessionOpen) activeSessionsCount += 1;
      if (typeof table.capacity === "number" && Number.isFinite(table.capacity) && table.capacity > 0) {
        seatSum += table.capacity;
        seatCount += 1;
      } else {
        completeSeats = false;
      }
    }
  }

  const hasCompleteSeatData = totalTables > 0 && completeSeats && seatCount === totalTables;
  const activeOperationalTables = availableTables + occupiedTables;
  const occupancyRate = activeOperationalTables > 0
    ? Math.round((occupiedTables / activeOperationalTables) * 1000) / 10
    : null;

  return {
    totalTables,
    occupiedTables,
    availableTables,
    unavailableTables,
    disabledTables,
    totalSeats: hasCompleteSeatData ? seatSum : null,
    hasCompleteSeatData,
    occupancyRate,
    activeSessionsCount,
    latestSnapshotAt,
  };
}

export async function fetchScopeTableSnapshots(
  token: string,
  signal: AbortSignal,
  branchIds: readonly string[],
): Promise<{
  snapshots: TableStatusSnapshot[];
  failedBranchIds: string[];
  unauthorized: boolean;
}> {
  if (branchIds.length === 0) {
    return { snapshots: [], failedBranchIds: [], unauthorized: false };
  }
  const results = await Promise.allSettled(
    branchIds.map(async (branchId) => ({
      branchId,
      snapshot: await tableStatusService.snapshot(token, signal, branchId),
    })),
  );

  const snapshots: TableStatusSnapshot[] = [];
  const failedBranchIds: string[] = [];
  let unauthorized = false;

  results.forEach((result, index) => {
    if (result.status === "fulfilled") {
      snapshots.push(result.value.snapshot);
    } else {
      const reason = result.reason;
      if (reason instanceof BranchApiError && reason.status === 401) {
        unauthorized = true;
      }
      failedBranchIds.push(branchIds[index]);
    }
  });

  return { snapshots, failedBranchIds, unauthorized };
}

export function computePercentChange(current: number, previous: number): number | null {
  if (!Number.isFinite(current) || !Number.isFinite(previous)) return null;
  if (previous <= 0) return current === 0 ? 0 : null;
  return Math.round(((current - previous) / previous) * 1000) / 10;
}

export function buildHeatmapData(cells: readonly HeatmapCell[], timezone: string): HeatmapData {
  let maxRevenue = 0;
  let peakCell: HeatmapCell | null = null;
  for (const cell of cells) {
    if (cell.revenue > maxRevenue) {
      maxRevenue = cell.revenue;
      peakCell = cell;
    }
  }
  const peakLabel = peakCell && peakCell.revenue > 0
    ? `${HEATMAP_DAYS[peakCell.dayIndex] ?? `Ngày ${peakCell.dayIndex + 1}`} · ${String(peakCell.hour).padStart(2, "0")}:00–${String(peakCell.hour + 1).padStart(2, "0")}:00`
    : null;
  return {
    timezone,
    peakLabel,
    peakRevenue: peakCell?.revenue ?? 0,
    maxRevenue,
    cells: [...cells],
  };
}

export function buildPaymentMix(totals: { revenue: number; cash: number; online: number }): PaymentMixData {
  const cashAmount = Math.max(0, totals.cash);
  const transferAmount = Math.max(0, totals.online);
  const totalCollected = cashAmount + transferAmount > 0 ? cashAmount + transferAmount : Math.max(0, totals.revenue);
  const cashPercent = totalCollected > 0 ? Math.round((cashAmount / totalCollected) * 1000) / 10 : 0;
  const transferPercent = totalCollected > 0 ? Math.round((transferAmount / totalCollected) * 1000) / 10 : 0;
  return {
    totalCollected,
    cashAmount,
    transferAmount,
    cashPercent,
    transferPercent,
  };
}

export function buildRevenueTrendData(
  params: {
    totals: { revenue: number; payments: number };
    previousTotals: { revenue: number; payments: number };
    points: RevenueSeriesPoint[];
  },
): RevenueTrendData {
  const totalRevenue = params.totals.revenue;
  const paidOrders = params.totals.payments;
  const averageOrderValue = paidOrders > 0 ? Math.round(totalRevenue / paidOrders) : 0;
  const previousPeriodRevenue = params.previousTotals.revenue;
  const changePercent = computePercentChange(totalRevenue, previousPeriodRevenue);
  return {
    totalRevenue,
    paidOrders,
    averageOrderValue,
    previousPeriodRevenue,
    changePercent,
    points: params.points,
  };
}

export interface TodayBranchRevenueItem {
  branchId: string;
  branchName: string;
  isActive: boolean;
  revenue: number;
  orders: number;
  sharePercent: number;
  color: string;
}

export function buildTodayBranchRevenueItems(
  branches: readonly Branch<unknown>[],
  todayBranches?: readonly { branchId: string; totals?: { revenue: number; payments: number } }[] | null,
): TodayBranchRevenueItem[] {
  const visible = branches.filter((branch) => branch.isDeleted !== true);
  const revById = new Map<string, { revenue: number; orders: number }>();
  for (const item of todayBranches ?? []) {
    revById.set(item.branchId, {
      revenue: item.totals?.revenue ?? 0,
      orders: item.totals?.payments ?? 0,
    });
  }

  const totalRevenue = visible.reduce((sum, branch) => sum + (revById.get(branch.id)?.revenue ?? 0), 0);

  return visible
    .map((branch, index) => {
      const fin = revById.get(branch.id);
      const revenue = fin?.revenue ?? 0;
      const orders = fin?.orders ?? 0;
      const sharePercent = totalRevenue > 0 ? Math.round((revenue / totalRevenue) * 1000) / 10 : 0;
      return {
        branchId: branch.id,
        branchName: branch.name,
        isActive: branch.isActive === true,
        revenue,
        orders,
        sharePercent,
        color: BRANCH_CHART_COLORS[index % BRANCH_CHART_COLORS.length],
      };
    })
    .sort((a, b) => (b.revenue - a.revenue) || (Number(b.isActive) - Number(a.isActive)) || a.branchName.localeCompare(b.branchName, "vi"));
}

export function buildBranchComparisonItems(
  branches: readonly Branch<unknown>[],
  snapshotsByBranchId: ReadonlyMap<string, TableStatusSnapshot>,
  revenueByBranchId?: ReadonlyMap<string, { revenue: number; payments: number }>,
): BranchComparisonItem[] {
  const visible = branches.filter((branch) => branch.isDeleted !== true);
  let totalRevenue = 0;
  if (revenueByBranchId) {
    for (const branch of visible) {
      totalRevenue += revenueByBranchId.get(branch.id)?.revenue ?? 0;
    }
  }
  return visible.map((branch, index) => {
    const snap = snapshotsByBranchId.get(branch.id);
    const fin = revenueByBranchId?.get(branch.id);
    const revenue = revenueByBranchId ? (fin?.revenue ?? 0) : null;
    const orders = revenueByBranchId ? (fin?.payments ?? 0) : null;
    const sharePercent = revenue != null
      ? (totalRevenue > 0 ? Math.round((revenue / totalRevenue) * 1000) / 10 : 0)
      : null;
    return {
      branchId: branch.id,
      branchName: branch.name,
      isActive: branch.isActive === true,
      revenue,
      sharePercent,
      orders,
      totalTables: snap ? snap.summary.totalTables : null,
      occupiedTables: snap ? snap.summary.occupied : null,
      color: BRANCH_CHART_COLORS[index % BRANCH_CHART_COLORS.length],
    };
  });
}

function csvEscape(value: string | number | null | undefined): string {
  const str = value == null ? "" : String(value);
  if (/[",\r\n]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`;
  }
  return str;
}

export function buildAnalyticsCsv(params: {
  scopeLabel: string;
  dateRange: DateRange;
  groupBy: AnalyticsGroupBy;
  timezone: string;
  currency: string;
  financialData?: {
    revenueInRange: number;
    revenueChangePercent: number | null;
    paymentsInRange: number;
    ordersChangePercent: number | null;
    averageOrderValue: number;
  } | null;
  revenueTrendData?: RevenueTrendData | null;
  paymentMixData?: PaymentMixData | null;
  branchSummary?: BranchOverviewSummary | null;
  tableSummary?: LiveTableOperationsSummary | null;
  branchItems?: readonly BranchComparisonItem[];
  revenueTrend?: RevenueTrendData | null;
  paymentMix?: PaymentMixData | null;
  operations?: HistoricalTableOperations | null;
  topItems?: readonly TopSellingItem[];
}): string {
  const trend = params.revenueTrend ?? params.revenueTrendData ?? null;
  const mix = params.paymentMix ?? params.paymentMixData ?? null;
  const hasFinancial = Boolean(params.financialData || trend || mix);
  const lines: string[][] = [
    [hasFinancial ? "DineAura - Báo cáo doanh thu & vận hành" : "DineAura - Báo cáo vận hành & thống kê (Dữ liệu thật WF2)"],
    ["Phạm vi", params.scopeLabel],
    ["Khoảng thời gian", `${formatDisplayDate(params.dateRange.from)} - ${formatDisplayDate(params.dateRange.to)}`],
    ["Nhóm dữ liệu", ANALYTICS_GROUP_OPTIONS.find((item) => item.key === params.groupBy)?.label ?? params.groupBy],
    ["Múi giờ nhà hàng", params.timezone],
    ["Đơn vị tiền tệ", params.currency],
  ];

  if (!hasFinancial) {
    lines.push(["Ghi chú doanh thu/đơn hàng", "Chưa có API báo cáo WF4/WF5 trên Backend; file chỉ xuất dữ liệu vận hành đã xác minh."]);
  }

  if (params.financialData) {
    lines.push([]);
    lines.push(["Tổng quan tài chính", "Giá trị"]);
    lines.push(["Doanh thu trong kỳ", formatCurrency(params.financialData.revenueInRange, params.currency)]);
    lines.push(["Thay đổi doanh thu so với kỳ trước", formatPercentDelta(params.financialData.revenueChangePercent)]);
    lines.push(["Số hóa đơn đã thanh toán", String(params.financialData.paymentsInRange)]);
    lines.push(["Thay đổi giao dịch so với kỳ trước", formatPercentDelta(params.financialData.ordersChangePercent)]);
    lines.push(["Giá trị đơn trung bình", formatCurrency(params.financialData.averageOrderValue, params.currency)]);
  } else if (trend) {
    lines.push([]);
    lines.push(["Tổng quan tài chính", "Giá trị"]);
    lines.push(["Tổng doanh thu kỳ", formatCurrency(trend.totalRevenue, params.currency)]);
    lines.push(["Số hóa đơn đã thanh toán", String(trend.paidOrders)]);
    lines.push(["Giá trị đơn trung bình", formatCurrency(trend.averageOrderValue, params.currency)]);
    lines.push(["So với kỳ trước", formatPercentDelta(trend.changePercent)]);
  }

  if (mix) {
    lines.push([]);
    lines.push(["Cơ cấu thanh toán", "Số tiền", "Tỷ lệ"]);
    lines.push(["Tiền mặt", formatCurrency(mix.cashAmount, params.currency), `${mix.cashPercent.toFixed(1)}%`]);
    lines.push(["Chuyển khoản", formatCurrency(mix.transferAmount, params.currency), `${mix.transferPercent.toFixed(1)}%`]);
  }

  lines.push([]);
  lines.push(["Chỉ số vận hành (Real-time WF2)", "Giá trị"]);

  if (params.branchSummary) {
    lines.push(["Tổng số chi nhánh", String(params.branchSummary.totalBranches)]);
    lines.push(["Chi nhánh đang hoạt động", String(params.branchSummary.activeBranches)]);
    lines.push(["Chi nhánh đang vô hiệu hóa", String(params.branchSummary.inactiveBranches)]);
  }
  if (params.tableSummary) {
    lines.push(["Tổng số bàn", String(params.tableSummary.totalTables)]);
    lines.push([
      "Tổng chỗ ngồi",
      params.tableSummary.totalSeats != null ? String(params.tableSummary.totalSeats) : "Chưa đủ dữ liệu sức chứa",
    ]);
    lines.push(["Bàn đang phục vụ", String(params.tableSummary.occupiedTables)]);
    lines.push(["Bàn trống", String(params.tableSummary.availableTables)]);
    lines.push(["Bàn không khả dụng", String(params.tableSummary.unavailableTables)]);
    lines.push(["Bàn đã vô hiệu hóa", String(params.tableSummary.disabledTables)]);
  }
  if (params.operations) {
    lines.push(["Lượt phục vụ trong kỳ", String(params.operations.servedSessions)]);
    lines.push(["Vòng quay bàn (lượt/bàn/ngày)", params.operations.tableTurnover.toFixed(1)]);
    lines.push(["Thời lượng trung bình (phút)", String(Math.round(params.operations.averageDurationMinutes))]);
  }

  if (trend && trend.points.length > 0) {
    lines.push([]);
    lines.push(["Doanh thu theo thời gian", "Doanh thu", "Giao dịch"]);
    for (const point of trend.points) {
      lines.push([point.label, String(point.revenue), String(point.orders)]);
    }
  }

  if (params.topItems && params.topItems.length > 0) {
    lines.push([]);
    lines.push(["Top món bán chạy", "Số lượng", "Doanh thu"]);
    for (const item of params.topItems) {
      lines.push([item.name, String(item.quantity), formatCurrency(item.revenue, params.currency)]);
    }
  }

  if (params.branchItems && params.branchItems.length > 0) {
    lines.push([]);
    lines.push(["Chi nhánh", "Trạng thái", "Tổng bàn", "Bàn đang phục vụ", "Số hóa đơn", "Doanh thu", "Tỷ trọng"]);
    for (const item of params.branchItems) {
      lines.push([
        item.branchName,
        item.isActive ? "Hoạt động" : "Vô hiệu hóa",
        item.totalTables != null ? String(item.totalTables) : "—",
        item.occupiedTables != null ? String(item.occupiedTables) : "—",
        item.orders != null ? String(item.orders) : "—",
        item.revenue != null ? formatCurrency(item.revenue, params.currency) : "Chờ API WF5",
        item.sharePercent != null ? `${item.sharePercent.toFixed(1)}%` : "—",
      ]);
    }
  }

  return `\uFEFF${lines.map((row) => row.map(csvEscape).join(",")).join("\r\n")}`;
}

export const buildOperationalCsv = buildAnalyticsCsv;
