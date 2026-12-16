
import type { TFunction } from "i18next";

const STATUS_KEYS: Record<string, string> = {
  pending: "pending",
  confirmed: "confirmed",
  preparing: "preparing",
  cooking: "cooking",
  ready: "ready",
  served: "served",
  cancelled: "cancelled",
  canceled: "cancelled",
};

export const getCategoryLabel = (_t: TFunction, value: string) => value;

export const getOrderStatusLabel = (t: TFunction, value?: string) => {
  const normalized = (value || "pending").trim().toLowerCase();
  const key = STATUS_KEYS[normalized];

  return key ? t("orders.status." + key, { defaultValue: value || "pending" }) : value || "pending";
};
