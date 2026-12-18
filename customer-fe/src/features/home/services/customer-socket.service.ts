// Ten su kien socket khach can nghe (giong SocketEvents.java o backend) va vai ham doc payload.
import type { CustomerAuthSession } from "./customer-auth.service";

export const CUSTOMER_SOCKET_EVENTS = {
  orderCreate: "order:create",
  orderUpdate: "order:update",
  orderConfirm: "order:confirm",
  orderCancel: "order:cancel",
  orderStatus: "order:status",
  orderPaid: "order:paid",
  sessionMoved: "session:moved",
  menuItemSoldOut: "menuItem:soldOut",
} as const;

/** Moi su kien lam don thay doi -> trang Don hang tai lai (xem useCustomerOrders). */
export const ORDER_CHANGED_EVENTS = [
  CUSTOMER_SOCKET_EVENTS.orderCreate,
  CUSTOMER_SOCKET_EVENTS.orderUpdate,
  CUSTOMER_SOCKET_EVENTS.orderConfirm,
  CUSTOMER_SOCKET_EVENTS.orderCancel,
  CUSTOMER_SOCKET_EVENTS.orderStatus,
] as const;

/** Nhan vien chuyen phien sang ban khac (BR4-30); sessionId la phien duoc chuyen. */
export type SessionMovedPayload = {
  sessionId: string;
  fromTableId: string;
  tableId: string;
  tableName: string;
};

/** Payload su kien thanh toan (WF5). */
export type CustomerPaymentSocketPayload = {
  tableId?: string;
  amount?: number | string;
  isSuccess?: boolean;
  success?: boolean;
  message?: string;
};

export const getSocketPaymentResult = (payload: CustomerPaymentSocketPayload) => {
  const amount = Number(payload.amount);
  return {
    isSuccess: Boolean(payload.isSuccess ?? payload.success),
    amount: Number.isFinite(amount) ? amount : 0,
    message: payload.message ?? "",
  };
};

/** Su kien khong co tableId thi coi nhu cua ban minh. */
export const isPayloadForTable = (payload: { tableId?: string }, tableId: string) => (
  !payload.tableId || payload.tableId === tableId
);

export const getCustomerActorId = (session: CustomerAuthSession | null) => (
  session?.name || session?.sessionId || session?.guestId || undefined
);

export const logCustomerSocket = (message: string, data?: unknown) => {
  if (!import.meta.env.DEV) return;
  console.info("[customer-socket] " + message, data ?? "");
};
