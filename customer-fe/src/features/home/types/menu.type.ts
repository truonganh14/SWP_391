import type { TABS } from "@/constants/tab";

export interface MenuItem {
  id: string;
  name: string;
  description: string;
  price: number;
  image: string;
  category: string;
  categoryId?: string;
  isVegetarian?: boolean;
  tags: string[];
  ingredients: string[];
  taxRate?: number;
  order?: number;
  isFeatured?: boolean;
  /** Hết hàng hôm nay — vẫn hiện trên menu, không cho đặt. */
  isSoldOut?: boolean;
}

export interface MenuCategory {
  id: string;
  label: string;
}

export interface MenuFilters {
  search: string;
  categoryId: string;
  isVegetarian: boolean | null;
  minPrice: string;
  maxPrice: string;
}

export interface CartItem {
  item: MenuItem;
  quantity: number;
}

export interface ActiveOrderGuest {
  name: string;
  lastActiveAt: string;
}

/** Trang thai mon: pending -> confirmed -> cooking -> ready -> served, hoac cancelled. */
export type OrderStatus = "pending" | "confirmed" | "cooking" | "ready" | "served" | "cancelled" | string;

export interface CustomerOrderItem {
  id: string;
  menuItemId: string;
  name: string;
  quantity: number;
  price: number;
  taxRate: number;
  note: string;
  status: OrderStatus;
  createdBy?: string;
  /** Luc khach bam "Da nhan" (BR4-21). */
  receivedAt?: string | null;
}

export interface CustomerOrder {
  id: string;
  tableId: string;
  note?: string;
  createdBy?: string;
  isPaid: boolean;
  subtotal: number;
  taxAmount: number;
  total: number;
  createdAt?: string;
  updatedAt?: string;
  orderItems: CustomerOrderItem[];
}

export type HomeTab = (typeof TABS)[keyof typeof TABS];
