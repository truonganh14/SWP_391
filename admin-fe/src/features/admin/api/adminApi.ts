import { useCallback, useEffect, useState } from "react";
import { apiJson, AuthError } from "../../../shared/api/auth";

export interface Page<T> {
  data: T[];
  pagination: { page: number; limit: number; total: number; totalPages: number };
}

/** Tai du lieu cho trang admin. 401 thi goi onExpired (het phien). */
export function useAdminData<T>(path: string, token: string, onExpired: () => void) {
  const [data, setData] = useState<T>();
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError("");
    apiJson<T>(path, token, { signal: controller.signal })
      .then((body) => { if (!controller.signal.aborted) setData(body); })
      .catch((failure: unknown) => {
        if (controller.signal.aborted) return;
        if (failure instanceof AuthError && failure.status === 401) onExpired();
        else setError(failure instanceof AuthError ? failure.message : "Không thể kết nối máy chủ.");
      })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
    // onExpired thay doi moi lan render cua App; chi tai lai khi path / token / version doi.
  }, [path, token, version]);

  const reload = useCallback(() => setVersion((v) => v + 1), []);
  return { data, error, loading, reload };
}

/** Goi API thay doi du lieu; tra ve thong bao loi (rong neu thanh cong). */
export async function adminAction(token: string, path: string, method: string, body: unknown, onExpired: () => void) {
  try {
    await apiJson(path, token, { method, body });
    return "";
  } catch (failure) {
    if (failure instanceof AuthError && failure.status === 401) { onExpired(); return ""; }
    return failure instanceof AuthError ? failure.message : "Không thể kết nối máy chủ.";
  }
}

const dateFormat = new Intl.DateTimeFormat("vi-VN", { dateStyle: "medium" });
const dateTimeFormat = new Intl.DateTimeFormat("vi-VN", { dateStyle: "short", timeStyle: "short" });
const moneyFormat = new Intl.NumberFormat("vi-VN");

export const formatDate = (value?: string | null) => (value ? dateFormat.format(new Date(value)) : "—");
export const formatDateTime = (value?: string | null) => (value ? dateTimeFormat.format(new Date(value)) : "—");
export const formatMoney = (value?: number | null) => `${moneyFormat.format(value ?? 0)} ₫`;

export const planStateLabels: Record<string, string> = { active: "Còn hạn", expired: "Hết hạn", none: "Chưa có gói" };
export const userStatusLabels: Record<string, string> = { active: "Hoạt động", inactive: "Tạm ngưng", banned: "Bị khoá" };
