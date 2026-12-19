import { isAxiosError } from "axios";

import { apiClient } from "@/shared/api";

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
