import type { TABS } from "./constants";

export interface MenuItem {
  id: string;
  name: string;
  description: string;
  price: number;
  taxRate: number;
  image: string;
  ingredients: string[];
  category: string;
  categoryId: string;
  /** Het hang hom nay: van hien tren thuc don, khong cho dat. */
  isSoldOut: boolean;
  /** So suat con dat duoc (dinh muc hoac kho nguyen lieu, BR5-38); null la khong gioi han. */
  remainingServings: number | null;
}

export interface CartItem {
  item: MenuItem;
  quantity: number;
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

export type Table = {
  tableId: string;
  tableName: string;
  capacity: number;
  isAvailable: boolean;
  roomId: string;
  roomName: string;
};
