import URL from "@/constants/url";
import { TABS } from "@/constants/tab";
import type { HomeTab } from "../types/menu.type";

export const getPathByHomeTab = (tab: HomeTab) => {
  if (tab === TABS.ORDER) return URL.Orders;
  if (tab === TABS.CART) return URL.Cart;

  return URL.Home;
};
