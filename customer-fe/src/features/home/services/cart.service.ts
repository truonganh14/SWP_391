import { apiClient } from "@/services/api";

/** Gio hang chung cua ban (task 8) - server luu, phat "cart:updated" cho ca ban. */
export interface SharedCartLine {
  menuItemId: string;
  quantity: number;
  addedBy?: string;
}

export interface SharedCart {
  sessionId: string;
  version: number;
  items: SharedCartLine[];
  updatedBy?: string;
  /** Ban hien tai cua phien, chi co khi tai gio (BR4-30). */
  tableId?: string;
}

export const CART_UPDATED_EVENT = "cart:updated";

type ApiRecord = Record<string, unknown>;

const asRecord = (value: unknown): ApiRecord => (
  typeof value === "object" && value !== null ? value as ApiRecord : {}
);
const num = (value: unknown) => {
  const n = Number(value);
  return Number.isFinite(n) ? n : 0;
};
const text = (value: unknown) => (typeof value === "string" ? value : value == null ? "" : String(value));

/** Nhan ca response REST ({ data: cart }) lan payload socket (cart). */
export const toSharedCart = (raw: unknown): SharedCart => {
  const outer = asRecord(raw);
  const data = Array.isArray(outer.items) ? outer : asRecord(outer.data);
  return {
    sessionId: text(data.sessionId),
    version: num(data.version),
    items: (Array.isArray(data.items) ? data.items : [])
      .map((line) => {
        const r = asRecord(line);
        return {
          menuItemId: text(r.menuItemId),
          quantity: num(r.quantity),
          addedBy: text(r.addedBy) || undefined,
        };
      })
      .filter((line) => line.menuItemId && line.quantity > 0),
    updatedBy: text(data.updatedBy) || undefined,
    tableId: text(data.tableId) || undefined,
  };
};

export const getSharedCart = async () => {
  const response = await apiClient.get<unknown>("/customer/cart");
  return toSharedCart(response.data);
};

export const addSharedCartItem = async (menuItemId: string, quantity = 1) => {
  const response = await apiClient.post<unknown>("/customer/cart/items", { menuItemId, quantity });
  return toSharedCart(response.data);
};

export const setSharedCartQuantity = async (menuItemId: string, quantity: number) => {
  const response = await apiClient.put<unknown>(
    "/customer/cart/items/" + encodeURIComponent(menuItemId),
    { quantity },
  );
  return toSharedCart(response.data);
};

export const clearSharedCart = async () => {
  const response = await apiClient.delete<unknown>("/customer/cart");
  return toSharedCart(response.data);
};

/** Ma loi backend (vd MENU_ITEM_SOLD_OUT) neu co. */
export const getCartErrorCode = (error: unknown) => {
  const data = asRecord(asRecord(asRecord(error).response).data);
  return text(data.errorCode ?? data.code) || undefined;
};
