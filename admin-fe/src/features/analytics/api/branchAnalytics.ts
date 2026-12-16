import { formatDisplayDate, shiftIsoDate } from "../analytics";
import type {
  AnalyticsGroupBy,
  AnalyticsPreset,
  CellPaymentDetail,
  DateRange,
  HeatmapCell,
  HistoricalTableOperations,
  RevenueSeriesPoint,
  TopSellingItem,
} from "../analytics";
import { authenticatedRequest } from "../../../shared/auth";
import { BranchApiError } from "../../branches/branch";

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

export interface BranchRevenueBreakdown {
  branchId: string;
  name: string;
  totals: PaymentTotals;
}

export interface PaymentAnalyticsReport extends DateRange {
  timezone: string;
  today: PaymentTotals;
  yesterday: PaymentTotals;
  totals: PaymentTotals;
  previousTotals: PaymentTotals;
  daily: Record<string, PaymentTotals>;
  branches: BranchRevenueBreakdown[];
  cells: HeatmapCell[];
  operations: HistoricalTableOperations;
}

export class AnalyticsApiError extends BranchApiError {
  constructor(status: number, code?: string, serverMessage?: string) {
    super(status, code);
    if (serverMessage && serverMessage.trim()) {
      this.message = serverMessage.trim();
    } else if (status === 404 && !code) {
      this.message = "Không tìm thấy API báo cáo trên backend (404). Vui lòng khởi động lại backend Spring Boot bản mới nhất.";
    }
  }
}

async function requestPath<T>(token: string, signal: AbortSignal, path: string): Promise<T> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(12_000)]);
  const response = await authenticatedRequest(path, token, { signal: requestSignal });
  const payload = await response.json().catch(() => {
    requestSignal.throwIfAborted();
    return null;
  });
  if (!response.ok || payload?.success !== true || !Object.hasOwn(payload, "data")) {
    throw new AnalyticsApiError(
      response.ok ? 502 : response.status,
      payload?.errorCode,
      typeof payload?.message === "string" ? payload.message : undefined,
    );
  }
  return payload.data;
}

export const branchAnalyticsService = {
  report: (token: string, signal: AbortSignal, branchId: string, period: Exclude<AnalyticsPreset, "custom">) =>
    requestPath<BranchAnalyticsReport>(
      token,
      signal,
      `/api/payments/branches/${encodeURIComponent(branchId)}/analytics?${new URLSearchParams({ period })}`,
    ),
  cellPayments: (
    token: string,
    signal: AbortSignal,
    branchId: string,
    { from, to }: DateRange,
    { dayIndex, hour }: HeatmapCell,
  ) =>
    requestPath<BranchCellPayment[]>(
      token,
      signal,
      `/api/payments/branches/${encodeURIComponent(branchId)}/analytics/cell-payments?${new URLSearchParams({
        from,
        to,
        dayIndex: String(dayIndex),
        hour: String(hour),
      })}`,
    ),
};

export const paymentAnalyticsService = {
  report: (
    token: string,
    signal: AbortSignal,
    params: { from: string; to: string; branchId?: string },
  ) => {
    const query = new URLSearchParams({ from: params.from, to: params.to });
    if (params.branchId) query.set("branchId", params.branchId);
    return requestPath<PaymentAnalyticsReport>(token, signal, `/api/payments/analytics?${query}`);
  },
  cellPayments: (
    token: string,
    signal: AbortSignal,
    params: { from: string; to: string; dayIndex: number; hour: number; branchId?: string },
  ) => {
    const query = new URLSearchParams({
      from: params.from,
      to: params.to,
      dayIndex: String(params.dayIndex),
      hour: String(params.hour),
    });
    if (params.branchId) query.set("branchId", params.branchId);
    return requestPath<CellPaymentDetail[]>(token, signal, `/api/payments/analytics/cell-payments?${query}`);
  },
};

export function groupBranchRevenue(
  { from, to, daily }: Pick<BranchAnalyticsReport, "from" | "to" | "daily">,
  groupBy: AnalyticsGroupBy,
): RevenueSeriesPoint[] {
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
