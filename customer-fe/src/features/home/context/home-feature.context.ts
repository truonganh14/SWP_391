import { createContext, useContext } from "react";

import type { Table } from "@/types/table.type";
import type { useCart } from "../hooks/useCart";
import type { useCustomerGuestAuth } from "../hooks/useCustomerGuestAuth";
import type { useCustomerOrders } from "../hooks/useCustomerOrders";
import type { useMenuCatalog } from "../hooks/useMenuCatalog";
import type { useRestaurantBranch } from "../hooks/useRestaurantBranch";

export interface CustomerSession {
  restaurantId: string;
  branchId: string;
  roomId: string;
  tableId: string;
  table: Table;
  tableLoading: boolean;
}

/** Kho dung chung cua cac trang khach: moi muc la ket qua cua 1 hook (xem HomeFeatureContext.tsx). */
export interface HomeFeatureContextValue {
  session: CustomerSession;
  syncSession: (session: CustomerSession) => void;
  menu: ReturnType<typeof useMenuCatalog>;
  cart: ReturnType<typeof useCart>;
  orders: ReturnType<typeof useCustomerOrders>;
  guest: ReturnType<typeof useCustomerGuestAuth>;
  restaurant: ReturnType<typeof useRestaurantBranch>;
}

export const HomeFeatureContext = createContext<HomeFeatureContextValue | null>(null);

export const useHomeFeature = () => {
  const context = useContext(HomeFeatureContext);
  if (!context) throw new Error("useHomeFeature must be used inside HomeFeatureProvider");
  return context;
};
