
import type { TFunction } from "i18next";

const CATEGORY_KEYS: Record<string, string> = {
  all: "all",
  starter: "starters",
  starters: "starters",
  steak: "steaks",
  steaks: "steaks",
  pasta: "pasta",
  cocktail: "cocktails",
  cocktails: "cocktails",
  drink: "drinks",
  drinks: "drinks",
  "main dish": "mainDish",
  main: "mainDish",
  dessert: "dessert",
  desserts: "desserts",
  healthy: "healthy",
  signature: "signature",
  "dry-aged": "dryAged",
  "dry aged": "dryAged",
  seafood: "seafood",
  "slow cooked": "slowCooked",
  house: "house",
};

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

export const getCategoryLabel = (t: TFunction, value: string) => {
  const normalized = value.trim().toLowerCase();
  const key = CATEGORY_KEYS[normalized];

  return key ? t("categories." + key, { defaultValue: value }) : value;
};

export const getOrderStatusLabel = (t: TFunction, value?: string) => {
  const normalized = (value || "pending").trim().toLowerCase();
  const key = STATUS_KEYS[normalized];

  return key ? t("orders.status." + key, { defaultValue: value || "pending" }) : value || "pending";
};
