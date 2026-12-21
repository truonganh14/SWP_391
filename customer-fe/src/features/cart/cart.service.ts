import { isAxiosError } from "axios";

import { apiClient } from "@/shared/api";

/** Gio hang chung cua ban (task 8) - server luu, phat "cart:updated" cho ca ban. */
export interface SharedCartLine {
  menuItemId: string;
  quantity: number;
}

export interface SharedCart {
  sessionId: string;
  version: number;
  items: SharedCartLine[];
  updatedBy?: string | null;
  /** Ban hien tai cua phien, chi co khi tai gio (BR4-30). */
  tableId?: string;
}

type CartResponse = { data: SharedCart };

export const CART_UPDATED_EVENT = "cart:updated";

// Goi API xem gio chung cua ban
export const getSharedCart = async () => (
  (await apiClient.get<CartResponse>("/customer/cart")).data.data
);

// Goi API them mon vao gio chung
export const addSharedCartItem = async (menuItemId: string, quantity = 1) => (
  (await apiClient.post<CartResponse>("/customer/cart/items", { menuItemId, quantity })).data.data
);

// Goi API doi so luong mon trong gio
export const setSharedCartQuantity = async (menuItemId: string, quantity: number) => (
  (await apiClient.put<CartResponse>("/customer/cart/items/" + menuItemId, { quantity })).data.data
);

// Goi API huy ca gio
export const clearSharedCart = async () => (
  (await apiClient.delete<CartResponse>("/customer/cart")).data.data
);

/** Cau bao loi backend (vd "Mon Pho bo chi con 2 phan.") neu co. */
export const getCartErrorMessage = (error: unknown): string | undefined => (
  isAxiosError(error) ? error.response?.data?.message : undefined
);

/** Ma loi backend (vd MENU_ITEM_SOLD_OUT) neu co. */
export const getCartErrorCode = (error: unknown): string | undefined => (
  isAxiosError(error) ? error.response?.data?.errorCode : undefined
);
