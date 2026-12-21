import { createContext, useContext } from "react";

import type { useCart } from "@/features/cart/useCart";
import type { useCustomerGuestAuth } from "@/features/guest/useCustomerGuestAuth";
import type { useCustomerOrders } from "@/features/orders/useCustomerOrders";
import type { useMenuCatalog } from "@/features/menu/useMenuCatalog";
import type { Table } from "./types";
import type { useRestaurantBranch } from "./useRestaurantBranch";

export interface CustomerSession {
  restaurantId: string;
  branchId: string;
  roomId: string;
  tableId: string;
  table: Table;
  tableLoading: boolean;
}

/** Kho dung chung cua cac trang khach: moi muc la ket qua cua 1 hook (xem GuestAppContext.tsx). */
export interface GuestAppValue {
  session: CustomerSession;
  syncSession: (session: CustomerSession) => void;
  menu: ReturnType<typeof useMenuCatalog>;
  cart: ReturnType<typeof useCart>;
  orders: ReturnType<typeof useCustomerOrders>;
  guest: ReturnType<typeof useCustomerGuestAuth>;
  restaurant: ReturnType<typeof useRestaurantBranch>;
}

export const GuestAppContext = createContext<GuestAppValue | null>(null);

// Lay du lieu chung app khach (gio, don, thuc don, ban)
export const useGuestApp = () => {
  const context = useContext(GuestAppContext);
  if (!context) throw new Error("useGuestApp must be used inside GuestAppProvider");
  return context;
};
