import { apiClient } from "@/services/api";

/** Hoa don tam tinh cua phien ngoi ban (UC-C03) - GET /customer/bill. */
export interface CustomerBillLine {
  orderItemId: string;
  orderId: string;
  menuItemId: string;
  name: string;
  price: number;
  quantity: number;
  taxRate: number;
  lineSubtotal: number;
  lineTax: number;
  lineTotal: number;
  status: string;
  note?: string;
  createdBy?: string;
}

export interface CustomerBill {
  sessionId: string;
  table: { id: string; name: string };
  orderIds: string[];
  confirmedItems: CustomerBillLine[];
  pendingItems: CustomerBillLine[];
  totalQuantity: number;
  subtotal: number;
  taxAmount: number;
  total: number;
  startedAt?: string;
}

type ApiRecord = Record<string, unknown>;

const asRecord = (value: unknown): ApiRecord => (
  typeof value === "object" && value !== null ? value as ApiRecord : {}
);
const num = (value: unknown) => {
  const n = Number(value);
  return Number.isFinite(n) ? n : 0;
};
const text = (value: unknown) => (typeof value === "string" ? value : value == null ? "" : String(value));

const toLine = (raw: unknown): CustomerBillLine => {
  const r = asRecord(raw);
  return {
    orderItemId: text(r.orderItemId),
    orderId: text(r.orderId),
    menuItemId: text(r.menuItemId),
    name: text(r.name),
    price: num(r.price),
    quantity: num(r.quantity),
    taxRate: num(r.taxRate),
    lineSubtotal: num(r.lineSubtotal),
    lineTax: num(r.lineTax),
    lineTotal: num(r.lineTotal),
    status: text(r.status),
    note: text(r.note) || undefined,
    createdBy: text(r.createdBy) || undefined,
  };
};

/** Tra ve null khi chua co hoa don (backend tra 404 NO_ACTIVE_BILL). */
export const getCustomerBill = async (): Promise<CustomerBill | null> => {
  try {
    const response = await apiClient.get<unknown>("/customer/bill");
    const data = asRecord(asRecord(response.data).data);
    const table = asRecord(data.table);
    return {
      sessionId: text(data.sessionId),
      table: { id: text(table._id ?? table.id), name: text(table.name) },
      orderIds: Array.isArray(data.orderIds) ? data.orderIds.map(text) : [],
      confirmedItems: Array.isArray(data.confirmedItems) ? data.confirmedItems.map(toLine) : [],
      pendingItems: Array.isArray(data.pendingItems) ? data.pendingItems.map(toLine) : [],
      totalQuantity: num(data.totalQuantity),
      subtotal: num(data.subtotal),
      taxAmount: num(data.taxAmount),
      total: num(data.total),
      startedAt: text(data.startedAt) || undefined,
    };
  } catch (error) {
    const status = asRecord(asRecord(error).response).status;
    if (Number(status) === 404) return null;
    throw error;
  }
};
