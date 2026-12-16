import { authenticatedRequest } from "@/shared/auth";

export interface PaymentTotals {
  revenue: number;
  payments: number;
  cash: number;
  online: number;
}

export interface PaymentReport {
  totals: PaymentTotals;
  branches: { branchId: string; name: string; totals: PaymentTotals }[];
  daily: Record<string, PaymentTotals>;
}

export class PaymentReportError extends Error {
  constructor(readonly status: number, message: string) {
    super(message);
  }
}

export async function getPaymentReport(
  token: string,
  signal: AbortSignal,
  from: string,
  to: string,
  branchId?: string,
): Promise<PaymentReport> {
  const params = new URLSearchParams({ from, to });
  if (branchId) params.set("branchId", branchId);
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(12_000)]);
  const response = await authenticatedRequest(`/api/payments/reports?${params}`, token, { signal: requestSignal });
  const payload = await response.json().catch(() => {
    requestSignal.throwIfAborted();
    return null;
  });
  if (!response.ok || payload?.success !== true || !Object.hasOwn(payload, "data")) {
    throw new PaymentReportError(response.status, payload?.message || "Không thể tải báo cáo thanh toán.");
  }
  return payload.data as PaymentReport;
}
