import { useCallback, useEffect, useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { callStaff, getCallStaffRetryAfter, type CallStaffRequestType } from "./call-staff.service";

/** sent: da goi; limited: goi qua nhanh (429); failed: loi khac. Toast loi da hien san, noi goi chi lo toast thanh cong. */
export type CallStaffOutcome = { status: "sent"; tableName: string } | { status: "limited" } | { status: "failed" };

/** Goi nhan vien va bat dem nguoc; dung chung cho nut goi nhan vien, bao mon sai va tra tien mat. */
export function useCallStaffRequest() {
  const { t } = useTranslation();

  return useCallback(async (requestType: CallStaffRequestType, note?: string): Promise<CallStaffOutcome> => {
    try {
      const result = await callStaff(requestType, note);
      startCallStaffCooldown(result.cooldownSeconds);
      return { status: "sent", tableName: result.tableName };
    } catch (error) {
      const retryAfter = getCallStaffRetryAfter(error);
      if (retryAfter !== null) {
        startCallStaffCooldown(retryAfter);
        toast.error(t("staff.tooManyRequests", { seconds: retryAfter }));
        return { status: "limited" };
      }
      console.warn("Failed to call staff", error);
      toast.error(t("staff.callError"));
      return { status: "failed" };
    }
  }, [t]);
}

/**
 * Thoi gian cho giua 2 lan goi nhan vien (UC-C04), dung chung cho nut "Goi nhan vien"
 * va nut "Thanh toan tien mat". Luu trong sessionStorage de F5 van giu dem nguoc.
 */
const STORAGE_KEY = "dineaura.callStaffCooldownUntil";
const listeners = new Set<() => void>();

// Doc moc het thoi gian cho goi lai (luu trong may)
const readUntil = () => {
  const value = Number(sessionStorage.getItem(STORAGE_KEY));
  return Number.isFinite(value) ? value : 0;
};

// Bat dem nguoc cho goi nhan vien lan sau
export const startCallStaffCooldown = (seconds: number) => {
  sessionStorage.setItem(STORAGE_KEY, String(Date.now() + seconds * 1000));
  listeners.forEach((listener) => listener());
};

// So giay con phai cho truoc khi goi lai
const secondsLeft = () => Math.max(0, Math.ceil((readUntil() - Date.now()) / 1000));

// Hook dem nguoc tren nut goi nhan vien
export function useCallStaffCooldown() {
  const [remaining, setRemaining] = useState(secondsLeft);

  useEffect(() => {
    const update = () => setRemaining(secondsLeft());
    listeners.add(update);
    const timer = window.setInterval(update, 1000);
    return () => {
      listeners.delete(update);
      window.clearInterval(timer);
    };
  }, []);

  return remaining;
}
