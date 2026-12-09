import type { CustomerAuthSession } from "./customer-auth.service";

export const CUSTOMER_SOCKET_EVENTS = {
  orderItemCreate: "order-item:create",
  orderItemCreated: "order-item:created",
  orderItemUpdate: "order-item:update",
  orderItemUpdated: "order-item:updated",
  orderItemDeleted: "order-item:deleted",
  orderCreate: "order:create",
  orderUpdate: "order:update",
  orderConfirm: "order:confirm",
  orderCancel: "order:cancel",
  orderStatus: "order:status",
  orderPaid: "order:paid",
  staffCall: "staff:call",
} as const;

type PrimitiveId = string | number;

type SocketTableValue = {
  id?: PrimitiveId;
  _id?: PrimitiveId;
  tableId?: PrimitiveId;
  name?: PrimitiveId;
  number?: PrimitiveId;
};

type SocketMenuItemValue = {
  id?: PrimitiveId;
  _id?: PrimitiveId;
  itemId?: PrimitiveId;
  menuItemId?: PrimitiveId;
};

export interface CustomerOrderItemCreatePayload {
  tableId: string;
  orderItemId: string;
  quantity: number;
  createdBy?: string;
}

export interface CustomerOrderItemUpdatePayload {
  tableId: string;
  orderItemId: string;
  quantity: number;
  updatedBy?: string;
}

export type CustomerOrderItemSocketPayload = {
  data?: CustomerOrderItemSocketPayload;
  tableId?: PrimitiveId;
  tableName?: PrimitiveId;
  table?: SocketTableValue | PrimitiveId;
  orderItemId?: PrimitiveId;
  menuItemId?: PrimitiveId;
  itemId?: PrimitiveId;
  menuItem?: SocketMenuItemValue | PrimitiveId;
  item?: SocketMenuItemValue | PrimitiveId;
  quantity?: number | string;
  createdBy?: string;
  updatedBy?: string;
};

export type CustomerOrderSocketPayload = {
  data?: CustomerOrderSocketPayload;
  tableId?: PrimitiveId;
  tableName?: PrimitiveId;
  table?: SocketTableValue | PrimitiveId;
};

export type CustomerPaymentSocketPayload = {
  data?: CustomerPaymentSocketPayload;
  tableId?: PrimitiveId;
  tableName?: PrimitiveId;
  table?: SocketTableValue | PrimitiveId;
  sessionId?: PrimitiveId;
  amount?: number | string;
  isSuccess?: boolean | string;
  success?: boolean | string;
  message?: string;
};

const isRecord = (value: unknown): value is Record<string, unknown> => (
  typeof value === "object" && value !== null
);

const unwrapData = <T extends { data?: T }>(payload: T): T => (
  isRecord(payload.data) ? payload.data as T : payload
);

const toText = (value: unknown) => {
  if (typeof value === "string" && value.trim()) return value.trim();
  if (typeof value === "number") return String(value);
  return "";
};

const toBoolean = (value: unknown) => {
  if (typeof value === "boolean") return value;
  if (typeof value === "string") {
    const normalized = value.trim().toLowerCase();
    if (["true", "1", "success", "successful"].includes(normalized)) return true;
    if (["false", "0", "failed", "fail"].includes(normalized)) return false;
  }
  return false;
};


const getNestedId = (value: SocketMenuItemValue | PrimitiveId | undefined) => {
  if (typeof value === "string" || typeof value === "number") {
    return toText(value);
  }

  return toText(value?.menuItemId) || toText(value?.itemId) || toText(value?.id) || toText(value?._id);
};

export const getCustomerActorId = (session: CustomerAuthSession | null) => (
  toText(session?.name) ||
  toText(session?.sessionId) ||
  toText(session?.guestId) ||
  undefined
);

export const getSocketPayloadTableId = (payload: CustomerOrderSocketPayload) => {
  const value = unwrapData(payload);
  const table = value.table;

  if (typeof table === "string" || typeof table === "number") {
    return toText(table);
  }

  return (
    toText(value.tableId) ||
    toText(table?.tableId) ||
    toText(table?.id) ||
    toText(table?._id) ||
    toText(table?.number) ||
    toText(table?.name) ||
    toText(value.tableName)
  );
};

export const getSocketPayloadOrderItemId = (payload: CustomerOrderItemSocketPayload) => {
  const value = unwrapData(payload);

  return (
    toText(value.orderItemId) ||
    toText(value.menuItemId) ||
    toText(value.itemId) ||
    getNestedId(value.menuItem) ||
    getNestedId(value.item)
  );
};

export const getSocketPayloadQuantity = (payload: CustomerOrderItemSocketPayload) => {
  const value = unwrapData(payload);
  const parsed = Number(value.quantity);
  return Number.isFinite(parsed) ? parsed : 0;
};

export const getSocketPayloadActor = (payload: CustomerOrderItemSocketPayload) => {
  const value = unwrapData(payload);
  return toText(value.createdBy) || toText(value.updatedBy) || undefined;
};

export const getSocketPaymentResult = (payload: CustomerPaymentSocketPayload) => {
  const value = unwrapData(payload);
  const amount = Number(value.amount);

  return {
    isSuccess: toBoolean(value.isSuccess ?? value.success),
    amount: Number.isFinite(amount) ? amount : 0,
    message: toText(value.message),
  };
};


export const isPayloadForTable = (
  payload: CustomerOrderSocketPayload,
  tableId: string,
) => {
  const payloadTableId = getSocketPayloadTableId(payload);
  return !payloadTableId || payloadTableId === tableId;
};

export const logCustomerSocket = (message: string, data?: unknown) => {
  if (!import.meta.env.DEV) return;
  console.info("[customer-socket] " + message, data ?? "");
};
