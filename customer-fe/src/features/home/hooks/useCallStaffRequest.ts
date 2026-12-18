import { useCallback } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { callStaff, getCallStaffRetryAfter, type CallStaffRequestType } from "../services/customer-auth.service";
import { startCallStaffCooldown } from "./useCallStaffCooldown";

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
