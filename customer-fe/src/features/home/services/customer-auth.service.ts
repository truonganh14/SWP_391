import { isAxiosError } from "axios";

import { apiClient } from "@/services/api";

const CUSTOMER_AUTH_STORAGE_KEY = "dineaura.customerAuth";

export interface CustomerAuthSession {
  name: string;
  accessToken: string;
  restaurantId: string;
  branchId: string;
  tableId: string;
  sessionId: string;
}

export const readCustomerAuthSession = (): CustomerAuthSession | null => {
  try {
    const session = JSON.parse(localStorage.getItem(CUSTOMER_AUTH_STORAGE_KEY) || "null") as CustomerAuthSession | null;
    return session?.accessToken ? session : null;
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

/** POST /customer/auth/{restaurantId}/{branchId}/{tableId} - nhap ten de vao phien ban, nhan guest token. */
export const createCustomerGuest = async (
  restaurantId: string,
  branchId: string,
  tableId: string,
  name: string,
): Promise<CustomerAuthSession> => {
  const response = await apiClient.post<{ data: { guestToken: string; session: { id: string } } }>(
    `/customer/auth/${restaurantId}/${branchId}/${tableId}`,
    { name },
  );
  const { guestToken, session } = response.data.data;
  return { name, accessToken: guestToken, restaurantId, branchId, tableId, sessionId: session.id };
};

/** Loai yeu cau goi nhan vien (UC-C04), khop enum CallStaffType o backend. */
export type CallStaffRequestType = "WET_TISSUES" | "REFILL_WATER" | "GENERAL_ASSISTANCE" | "CASH_PAYMENT";

export const CALL_STAFF_REQUEST_TYPES: CallStaffRequestType[] = ["WET_TISSUES", "REFILL_WATER", "GENERAL_ASSISTANCE"];

/** POST /customer/call-staff - goi nhan vien; tra ten ban va so giay phai cho toi lan goi sau. */
export const callStaff = async (requestType: CallStaffRequestType, note?: string) => {
  const response = await apiClient.post<{ data: { tableName: string; cooldownSeconds: number } }>("/customer/call-staff", {
    requestType,
    note: note?.trim() || undefined,
  });
  return response.data.data;
};

/** Loi 429 (goi qua nhanh): tra so giay con phai cho, lay tu cau "... wait 42 seconds ..."; loi khac tra null. */
export const getCallStaffRetryAfter = (error: unknown): number | null => {
  if (!isAxiosError(error) || error.response?.status !== 429) return null;
  return Number(/(\d+)\s*second/i.exec(error.response.data?.message ?? "")?.[1] ?? 60);
};
