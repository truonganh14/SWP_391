import { apiClient } from "@/services/api";

export const CUSTOMER_AUTH_STORAGE_KEY = "dineaura.customerAuth";

export interface CustomerAuthSession {
  name: string;
  accessToken: string;
  restaurantId: string;
  branchId: string;
  tableId: string;
  guestId?: string;
  sessionId?: string;
  createdAt: string;
}

interface CreateCustomerGuestPayload {
  name: string;
}

type ApiRecord = Record<string, unknown>;

const isRecord = (value: unknown): value is ApiRecord => (
  typeof value === "object" && value !== null
);

const toText = (...values: unknown[]) => {
  for (const value of values) {
    if (typeof value === "string" && value.trim()) return value.trim();
    if (typeof value === "number") return String(value);
  }
  return "";
};

const nestedRecord = (record: ApiRecord, key: string) => {
  const value = record[key];
  return isRecord(value) ? value : undefined;
};

const extractToken = (payload: unknown) => {
  if (!isRecord(payload)) return "";

  const data = nestedRecord(payload, "data");
  const guest = nestedRecord(payload, "guest") ?? nestedRecord(data ?? {}, "guest") ?? nestedRecord(data ?? {}, "customer");

  return toText(
    payload.accessToken,
    payload.token,
    payload.customerToken,
    payload.guestToken,
    payload.access_token,
    data?.accessToken,
    data?.token,
    data?.customerToken,
    data?.guestToken,
    data?.access_token,
    guest?.accessToken,
    guest?.token,
    guest?.guestToken,
  );
};

const extractGuestId = (payload: unknown) => {
  if (!isRecord(payload)) return "";

  const data = nestedRecord(payload, "data");
  const guest = nestedRecord(payload, "guest") ?? nestedRecord(data ?? {}, "guest") ?? nestedRecord(data ?? {}, "customer");

  return toText(
    payload.guestId,
    payload.customerId,
    data?.guestId,
    data?.customerId,
    guest?.id,
    guest?._id,
  );
};

const extractSessionId = (payload: unknown) => {
  if (!isRecord(payload)) return "";

  const data = nestedRecord(payload, "data");
  const session = nestedRecord(payload, "session") ?? nestedRecord(data ?? {}, "session");
  const guest = nestedRecord(payload, "guest") ?? nestedRecord(data ?? {}, "guest") ?? nestedRecord(data ?? {}, "customer");

  return toText(
    payload.sessionId,
    payload.guestSessionId,
    data?.sessionId,
    data?.guestSessionId,
    session?.id,
    session?._id,
    guest?.sessionId,
    guest?.guestSessionId,
  );
};

export const readCustomerAuthSession = (): CustomerAuthSession | null => {
  try {
    const raw = localStorage.getItem(CUSTOMER_AUTH_STORAGE_KEY);
    if (!raw) return null;

    const parsed = JSON.parse(raw) as Partial<CustomerAuthSession>;
    if (!parsed.accessToken || !parsed.restaurantId || !parsed.branchId || !parsed.tableId) return null;

    return {
      name: parsed.name || "Guest",
      accessToken: parsed.accessToken,
      restaurantId: parsed.restaurantId,
      branchId: parsed.branchId,
      tableId: parsed.tableId,
      guestId: parsed.guestId,
      sessionId: parsed.sessionId,
      createdAt: parsed.createdAt || new Date().toISOString(),
    };
  } catch {
    return null;
  }
};

export const saveCustomerAuthSession = (session: CustomerAuthSession) => {
  localStorage.setItem(CUSTOMER_AUTH_STORAGE_KEY, JSON.stringify(session));
};

export const clearCustomerAuthSession = () => {
  localStorage.removeItem(CUSTOMER_AUTH_STORAGE_KEY);
};

export const isCustomerAuthForTable = (
  auth: CustomerAuthSession | null,
  restaurantId: string,
  branchId: string,
  tableId: string,
) => Boolean(
  auth?.accessToken &&
  auth.restaurantId === restaurantId &&
  auth.branchId === branchId &&
  auth.tableId === tableId,
);

export const createCustomerGuest = async (
  restaurantId: string,
  branchId: string,
  tableId: string,
  payload: CreateCustomerGuestPayload,
): Promise<CustomerAuthSession> => {
  const response = await apiClient.post<unknown>(
    "/customer/auth/" + restaurantId + "/" + branchId + "/" + tableId,
    payload,
  );
  const accessToken = extractToken(response.data);

  if (!accessToken) {
    throw new Error("Customer auth response did not include an access token");
  }

  return {
    name: payload.name,
    accessToken,
    restaurantId,
    branchId,
    tableId,
    guestId: extractGuestId(response.data) || undefined,
    sessionId: extractSessionId(response.data) || undefined,
    createdAt: new Date().toISOString(),
  };
};

/** Loai yeu cau goi nhan vien (UC-C04), khop enum CallStaffType o backend. */
export type CallStaffRequestType = "WET_TISSUES" | "REFILL_WATER" | "GENERAL_ASSISTANCE" | "CASH_PAYMENT";

export const CALL_STAFF_REQUEST_TYPES: CallStaffRequestType[] = ["WET_TISSUES", "REFILL_WATER", "GENERAL_ASSISTANCE"];

/** Thoi gian cho mac dinh giua 2 lan goi (backend tra cooldownSeconds, mac dinh 60s). */
export const CALL_STAFF_DEFAULT_COOLDOWN = 60;

export interface CallStaffResult {
  tableName: string;
  cooldownSeconds: number;
}

export const callStaff = async (
  requestType: CallStaffRequestType = "GENERAL_ASSISTANCE",
  note?: string,
): Promise<CallStaffResult> => {
  const response = await apiClient.post<unknown>("/customer/call-staff", {
    requestType,
    note: note?.trim() || undefined,
  });
  const data = isRecord(response.data) ? nestedRecord(response.data, "data") ?? {} : {};
  const cooldown = Number(data.cooldownSeconds);
  return {
    tableName: toText(data.tableName),
    cooldownSeconds: Number.isFinite(cooldown) && cooldown > 0 ? cooldown : CALL_STAFF_DEFAULT_COOLDOWN,
  };
};

/**
 * Neu loi la 429 (goi qua nhanh) thi tra ve so giay con phai cho, nguoc lai tra null.
 * Backend tra message dang "... Please wait 42 seconds ...".
 */
export const getCallStaffRetryAfter = (error: unknown): number | null => {
  if (!isRecord(error)) return null;
  const response = isRecord(error.response) ? error.response : undefined;
  if (Number(response?.status) !== 429) return null;
  const body = isRecord(response?.data) ? response.data : {};
  const match = /(\d+)\s*second/i.exec(toText(body.message));
  return match ? Number(match[1]) : CALL_STAFF_DEFAULT_COOLDOWN;
};
