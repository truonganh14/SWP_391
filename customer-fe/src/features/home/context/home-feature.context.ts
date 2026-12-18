import { createContext, useContext } from "react";

import type { ActiveOrderGuest, CartItem, CustomerOrder, MenuCategory, MenuFilters, MenuItem } from "../types/menu.type";
import type { Table } from "@/types/table.type";
import type { CustomerAuthSession } from "../services/customer-auth.service";
import type { CustomerRestaurantBranch } from "../services/restaurant.service";

export interface CustomerSession {
  restaurantId: string;
  branchId: string;
  roomId: string;
  tableId: string;
  table: Table;
  tableLoading: boolean;
}

export interface MenuState {
  refresh: () => void;
  items: MenuItem[];
  loading: boolean;
  filterLoading: boolean;
  categories: MenuCategory[];
  selectedCategory: string;
  filteredItems: MenuItem[];
  filters: MenuFilters;
  setSearch: (search: string) => void;
  setSelectedCategory: (category: string) => void;
  setVegetarianFilter: (isVegetarian: boolean | null) => void;
  setPriceFilter: (field: "minPrice" | "maxPrice", value: string) => void;
  resetFilters: () => void;
}

export interface CartState {
  cart: CartItem[];
  totalCount: number;
  totalPrice: number;
  activeOrderGuests: ActiveOrderGuest[];
  addToCart: (item: MenuItem) => void;
  updateQuantity: (itemId: string, change: number) => void;
  clearCart: () => void;
  /** Tai lai gio chung tu server (sau khi dat mon, server da tru cac mon vua dat). */
  syncCart: () => Promise<void>;
}

export interface OrdersState {
  orders: CustomerOrder[];
  ordersLoading: boolean;
  loadOrders: () => Promise<void>;
}

export interface GuestState {
  session: CustomerAuthSession | null;
  authenticating: boolean;
  authenticateGuest: (params: {
    restaurantId: string;
    branchId: string;
    tableId: string;
    name: string;
  }) => Promise<CustomerAuthSession>;
  clearGuestAuth: () => void;
  moveToTable: (tableId: string) => void;
  refreshGuestAuth: () => void;
  isAuthenticatedFor: (restaurantId: string, branchId: string, tableId: string) => boolean;
}

export interface HomeFeatureContextValue {
  session: CustomerSession;
  syncSession: (session: CustomerSession) => void;
  menu: MenuState;
  cart: CartState;
  orders: OrdersState;
  guest: GuestState;
  restaurant: {
    data: CustomerRestaurantBranch;
    loading: boolean;
  };
}

export const HomeFeatureContext = createContext<HomeFeatureContextValue | null>(null);

export const useHomeFeature = () => {
  const context = useContext(HomeFeatureContext);

  if (!context) {
    throw new Error("useHomeFeature must be used inside HomeFeatureProvider");
  }

  return context;
};
