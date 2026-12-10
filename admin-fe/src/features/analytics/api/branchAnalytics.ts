import { formatDisplayDate, shiftIsoDate } from "../analytics";
import type { AnalyticsGroupBy, AnalyticsPreset, DateRange, HeatmapCell, RevenueSeriesPoint, TopSellingItem } from "../analytics";
import { authenticatedRequest } from "../../../shared/api/auth";
import { BranchApiError } from "../../branches/api/branch";

export interface PaymentTotals {
  revenue: number;
  payments: number;
  cash: number;
  online: number;
}

export interface BranchCellPayment {
  id: string;
  paidAt: string;
  tableName: string | null;
  paymentMethod: string | null;
  amount: number;
}

export interface BranchAnalyticsReport extends DateRange {
  timezone: string;
  today: PaymentTotals;
  yesterday: PaymentTotals;
  totals: PaymentTotals;
  daily: Record<string, PaymentTotals>;
  topItems: TopSellingItem[];
  cells: HeatmapCell[];
  liveTables: {
    totalTables: number;
    occupiedTables: number;
    activeSessionsCount: number;
  };
  operations: {
    servedSessions: number;
    tableTurnover: number;
    averageDurationMinutes: number;
  };
}

async function request<T>(token: string, signal: AbortSignal, branchId: string, suffix: string): Promise<T> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(12_000)]);
  const response = await authenticatedRequest(`/api/payments/branches/${encodeURIComponent(branchId)}/analytics${suffix}`,
    token, { signal: requestSignal });
  const payload = await response.json().catch(() => {
    requestSignal.throwIfAborted();
    return null;
  });
  if (!response.ok || payload?.success !== true || !Object.hasOwn(payload, "data")) {
    throw new BranchApiError(response.ok ? 502 : response.status, payload?.errorCode);
  }
  return payload.data;
}

export const branchAnalyticsService = {
  report: (token: string, signal: AbortSignal, branchId: string, period: Exclude<AnalyticsPreset, "custom">) =>
    request<BranchAnalyticsReport>(token, signal, branchId, `?${new URLSearchParams({ period })}`),
  cellPayments: (token: string, signal: AbortSignal, branchId: string, { from, to }: DateRange,
    { dayIndex, hour }: HeatmapCell) => request<BranchCellPayment[]>(token, signal, branchId,
    `/cell-payments?${new URLSearchParams({ from, to, dayIndex: String(dayIndex), hour: String(hour) })}`),
};

export function groupBranchRevenue({ from, to, daily }: Pick<BranchAnalyticsReport, "from" | "to" | "daily">,
  groupBy: AnalyticsGroupBy): RevenueSeriesPoint[] {
  const grouped = new Map<string, RevenueSeriesPoint>();
  for (let date = from; date <= to; date = shiftIsoDate(date, 1)) {
    const weekday = new Date(`${date}T00:00:00Z`).getUTCDay();
    const key = groupBy === "month" ? `${date.slice(0, 7)}-01`
      : groupBy === "week" ? shiftIsoDate(date, -((weekday + 6) % 7)) : date;
    const label = groupBy === "month" ? `Tháng ${Number(key.slice(5, 7))}/${key.slice(0, 4)}`
      : `${groupBy === "week" ? "Tuần " : ""}${formatDisplayDate(key).slice(0, 5)}`;
    const point = grouped.get(key) ?? { key, label, revenue: 0, orders: 0 };
    point.revenue += daily[date]?.revenue ?? 0;
    point.orders += daily[date]?.payments ?? 0;
    grouped.set(key, point);
  }
  return [...grouped.values()];
}
