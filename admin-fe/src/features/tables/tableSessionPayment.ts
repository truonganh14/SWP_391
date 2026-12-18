import { authenticatedRequest } from "@/shared/auth";
import type { AdminProfile } from "@/shared/auth";
import type { ItemStatus, OrderCard } from "@/features/orders/orderService";

export interface InvoiceLine {
  orderItemId: string;
  menuItemId: string;
  name: string;
  quantity: number;
  subtotal: number;
  tax: number;
  total: number;
}

export interface SessionInvoice {
  tableId: string;
  tableName: string | null;
  orderIds: string[];
  lines: InvoiceLine[];
  subtotal: number;
  tax: number;
  total: number;
  payable: boolean;
}

export interface SessionPaymentRecord {
  id: string;
  sessionId: string;
  method: string;
  paymentSuccess: boolean;
  amount: number;
  paidAt?: string | null;
  onlineBankingDescription?: string | null;
  cashReceived?: number | null;
  change?: number | null;
  lastFailure?: string | null;
  invoice?: SessionInvoice | null;
}

export interface SessionInvoiceView {
  invoice: SessionInvoice | null;
  payment: SessionPaymentRecord | null;
}

export interface OnlineCheckoutResponse {
  payment: SessionPaymentRecord;
  bankAccount?: { bankName?: string | null; bankPin?: string | null; accountNumber?: string | null; accountHolder?: string | null } | null;
  qrUrl?: string | null;
}

export interface DisplayOrderItem {
  id: string;
  name: string;
  quantity: number;
  lineTotal: number;
  status?: ItemStatus;
  note?: string | null;
  cancelled: boolean;
}

const READY_STATUSES = new Set<ItemStatus>(["ready", "served"]);

export const canAccessTableOrdersAndPayment = (role: AdminProfile["role"] | undefined): boolean =>
  role === "OWNER" || role === "MANAGER" || role === "STAFF";

export function buildTableOrderSummary(
  activeOrders: OrderCard[],
  tableId: string,
  invoiceView: SessionInvoiceView | null,
) {
  const invoice = invoiceView?.invoice ?? null;
  const payment = invoiceView?.payment ?? null;
  const isPaid = Boolean(payment?.paymentSuccess);
  const lineById = new Map((invoice?.lines ?? []).map((line) => [line.orderItemId, line]));

  const items: DisplayOrderItem[] = [];
  const seen = new Set<string>();
  if (!isPaid) {
    for (const order of activeOrders) {
      if (order.tableId !== tableId || order.isPaid) continue;
      for (const item of order.items) {
        if (seen.has(item._id)) continue;
        seen.add(item._id);
        const cancelled = item.status === "cancelled";
        items.push({
          id: item._id,
          name: item.nameSnapshot,
          quantity: item.quantity,
          lineTotal: cancelled ? 0 : (lineById.get(item._id)?.total ?? item.priceSnapshot * item.quantity),
          status: item.status,
          note: item.note ?? null,
          cancelled,
        });
      }
    }
  }
  if (!items.length && invoice?.lines.length) {
    for (const line of invoice.lines) {
      items.push({ id: line.orderItemId, name: line.name, quantity: line.quantity, lineTotal: line.total, cancelled: false });
    }
  }

  const activeItems = items.filter((item) => !item.cancelled);
  const fallbackTotal = activeItems.reduce((sum, item) => sum + item.lineTotal, 0);
  const hasLines = Boolean(invoice?.lines.length);
  return {
    items,
    activeItemCount: activeItems.reduce((sum, item) => sum + item.quantity, 0),
    pendingItemCount: activeItems.filter((item) => item.status && !READY_STATUSES.has(item.status)).length,
    subtotal: invoice ? invoice.subtotal : fallbackTotal,
    tax: invoice ? invoice.tax : 0,
    total: invoice ? invoice.total : Math.round(fallbackTotal),
    invoice,
    payment,
    isPaid,
    canPay: !isPaid && hasLines && (invoice?.total ?? 0) > 0 && Boolean(invoice?.payable),
    canPrintInvoice: hasLines,
  };
}

async function paymentRequest<T>(
  token: string,
  path: string,
  method: "GET" | "POST" = "GET",
  body?: unknown,
  signal?: AbortSignal,
): Promise<T> {
  const timeout = AbortSignal.timeout(15_000);
  const response = await authenticatedRequest(path, token, {
    method,
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
  });
  const payload = await response.json().catch(() => null);
  if (!response.ok) {
    throw Object.assign(new Error(payload?.message || "Không thể xử lý yêu cầu thanh toán."), { code: payload?.errorCode });
  }
  return payload?.data as T;
}

const enc = encodeURIComponent;

export const tableSessionPaymentService = {
  invoice: (token: string, sessionId: string, signal?: AbortSignal) =>
    paymentRequest<SessionInvoiceView>(token, `/api/payments/sessions/${enc(sessionId)}/invoice`, "GET", undefined, signal)
      .catch((error): SessionInvoiceView => {
        // Phiên chưa gọi món thì chưa có hóa đơn: đó là bàn trống món, không phải lỗi (BR2-22).
        if (error?.code === "NO_ACTIVE_BILL") return { invoice: null, payment: null };
        throw error;
      }),
  transfers: (token: string, sessionId: string, signal?: AbortSignal) =>
    paymentRequest<SessionPaymentRecord[]>(token, `/api/payments/sessions/${enc(sessionId)}/transfers`, "GET", undefined, signal),
  payCash: (token: string, sessionId: string, received: number, expectedTotal: number, signal?: AbortSignal) =>
    paymentRequest<SessionPaymentRecord>(token, `/api/payments/sessions/${enc(sessionId)}/cash`, "POST", { received, expectedTotal }, signal),
  createQr: (token: string, sessionId: string, signal?: AbortSignal) =>
    paymentRequest<OnlineCheckoutResponse>(token, `/api/payments/sessions/${enc(sessionId)}/qr`, "POST", undefined, signal),
  confirmTransfer: (token: string, paymentId: string, amount: number, bankReference: string, signal?: AbortSignal) =>
    paymentRequest<SessionPaymentRecord>(token, `/api/payments/${enc(paymentId)}/confirm`, "POST", { amount, bankReference }, signal),
};
