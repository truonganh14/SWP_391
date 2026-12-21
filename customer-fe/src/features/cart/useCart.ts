import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useSocketContext, useSocketListener } from "@/shared/socket";
import type { CartItem, MenuItem } from "@/shared/types";
import { addSharedCartItem, CART_UPDATED_EVENT, clearSharedCart, getCartErrorCode, getSharedCart, setSharedCartQuantity, type SharedCart, type SharedCartLine } from "./cart.service";

interface UseCartParams {
  tableId: string;
  actorId?: string;
  enabled: boolean;
  menuItems: MenuItem[];
  /** Ban hien tai cua phien, biet duoc moi lan tai gio. */
  onTable: (tableId: string) => void;
}

const MAX_QUANTITY = 99;

const toastStyle = {
  background: "white",
  color: "var(--foreground)",
  border: "1px solid var(--border)",
  borderRadius: "12px",
  fontSize: "13px",
  fontWeight: "700",
};

// Doi so luong 1 dong trong gio (0 thi xoa dong)
const setLineQuantity = (lines: SharedCartLine[], menuItemId: string, quantity: number) => {
  if (quantity <= 0) return lines.filter((line) => line.menuItemId !== menuItemId);
  if (lines.some((line) => line.menuItemId === menuItemId)) {
    return lines.map((line) => (line.menuItemId === menuItemId ? { ...line, quantity } : line));
  }
  return [...lines, { menuItemId, quantity }];
};

// Tong so mon trong gio (so tren nut gio hang)
const totalQuantity = (lines: SharedCartLine[]) => lines.reduce((sum, line) => sum + line.quantity, 0);

/**
 * Gio hang chung cua ban (task 8). Server la nguon su that: moi thay doi goi API, server luu
 * va phat "cart:updated" (ca gio) cho moi khach cung ban. Khach vao sau / tai lai trang /
 * ket noi lai deu tai lai gio tu server. Thay doi cua minh hien ngay (optimistic); trong luc
 * con request dang chay thi giu ban optimistic, chi ap ban server moi nhat khi request xong.
 */
export const useCart = ({
  tableId,
  actorId,
  enabled,
  menuItems,
  onTable,
}: UseCartParams) => {
  const { t } = useTranslation();
  const { isConnected } = useSocketContext();
  const [lines, setLines] = useState<SharedCartLine[]>([]);
  const linesRef = useRef(lines);
  const onTableRef = useRef(onTable);
  useEffect(() => {
    onTableRef.current = onTable;
  });
  const pendingRef = useRef(0);
  const latestServerRef = useRef<SharedCart | null>(null);
  const orderingToastRef = useRef<Record<string, number>>({});

  // Cap nhat gio tren may ngay (truoc khi server tra loi)
  const updateLines = useCallback((next: SharedCartLine[]) => {
    linesRef.current = next;
    setLines(next);
  }, []);

  /** Bao "An dang chon mon", moi nguoi toi da 1 lan trong 20 giay. */
  const notifyGuestOrdering = (name: string) => {
    if (Date.now() - (orderingToastRef.current[name] ?? 0) <= 20000) return;
    orderingToastRef.current[name] = Date.now();
    toast(t("orders.guestOrderingToast", { name }), { style: toastStyle });
  };

  /** Nhan ban gio tu server (response hoac socket); bo qua ban cu hon ban dang co. */
  const applyServerCart = useCallback((next: SharedCart) => {
    const latest = latestServerRef.current;
    if (latest && latest.sessionId === next.sessionId && next.version < latest.version) return;
    latestServerRef.current = next;
    if (pendingRef.current > 0) return;
    updateLines(next.items);
  }, [updateLines]);

  // Tai lai gio chung tu server (khi may khac cung ban sua gio)
  const syncCart = useCallback(async () => {
    if (!enabled) return;
    try {
      const cart = await getSharedCart();
      applyServerCart(cart);
      if (cart.tableId) onTableRef.current(cart.tableId);
    } catch (error) {
      console.warn("Failed to load shared cart", error);
    }
  }, [applyServerCart, enabled]);

  /** Chay mot thay doi: hien optimistic ngay, gui API, roi ap ban server moi nhat. */
  const runMutation = useCallback(async (
    optimistic: SharedCartLine[],
    request: () => Promise<SharedCart>,
  ) => {
    updateLines(optimistic);
    pendingRef.current += 1;
    let failed = false;
    try {
      const result = await request();
      const latest = latestServerRef.current;
      if (!latest || latest.sessionId !== result.sessionId || result.version >= latest.version) {
        latestServerRef.current = result;
      }
      return true;
    } catch (error) {
      failed = true;
      const code = getCartErrorCode(error);
      toast.error(t(code === "MENU_ITEM_SOLD_OUT" ? "cart.itemSoldOut"
        : code === "MENU_ITEM_INSUFFICIENT_STOCK" ? "menu.notEnoughLeft" : "cart.syncError"), { style: toastStyle });
      return false;
    } finally {
      pendingRef.current -= 1;
      if (pendingRef.current === 0) {
        if (failed) {
          latestServerRef.current = null;
          void syncCart();
        } else if (latestServerRef.current) {
          updateLines(latestServerRef.current.items);
        }
      }
    }
  }, [syncCart, t, updateLines]);

  // Tai gio khi vao ban va moi lan socket ket noi lai (co the da lo su kien trong luc mat mang).
  useEffect(() => {
    if (!enabled) {
      latestServerRef.current = null;
      updateLines([]);
      return;
    }
    void syncCart();
  }, [enabled, isConnected, syncCart, tableId, updateLines]);

  useSocketListener<SharedCart>(CART_UPDATED_EVENT, (next) => {
    if (!enabled) return;
    // Chi bao "dang chon mon" khi khach khac them mon (khong phai khi dat mon / xoa).
    if (next.updatedBy && next.updatedBy !== actorId && totalQuantity(next.items) > totalQuantity(linesRef.current)) {
      notifyGuestOrdering(next.updatedBy);
    }
    applyServerCart(next);
  });

  const menuItemById = useMemo(() => (
    new Map(menuItems.map((item) => [item.id, item]))
  ), [menuItems]);

  const cart = useMemo<CartItem[]>(() => (
    lines.flatMap((line) => {
      const item = menuItemById.get(line.menuItemId);
      return item ? [{ item, quantity: line.quantity }] : [];
    })
  ), [lines, menuItemById]);

  /** Khoa nut "+" khi gio da bang so suat con dat duoc (BR4-31, BR5-38). */
  const reachedLimit = useCallback((item: MenuItem, current: number) => {
    if (item.remainingServings === null || current < item.remainingServings) return false;
    toast.error(t("menu.onlyLeft", { name: item.name, count: item.remainingServings }), { style: toastStyle });
    return true;
  }, [t]);

  // Nut them vao gio: chan het mon, chan vuot so phan, bao "da them"
  const addToCart = useCallback((item: MenuItem) => {
    if (item.isSoldOut) {
      toast.error(t("menu.soldOutCannotOrder", { name: item.name }), { style: toastStyle });
      return;
    }

    const current = linesRef.current.find((line) => line.menuItemId === item.id)?.quantity ?? 0;
    if (current >= MAX_QUANTITY) return;
    if (reachedLimit(item, current)) return;

    void runMutation(
      setLineQuantity(linesRef.current, item.id, current + 1),
      () => addSharedCartItem(item.id, 1),
    ).then((ok) => {
      if (!ok) return;
      toast.success(t("cart.addedToOrder", { name: item.name }), { style: toastStyle });
    });
  }, [reachedLimit, runMutation, t]);

  // Nut + / - trong gio: chan vuot so phan con lai
  const updateQuantity = useCallback((itemId: string, change: number) => {
    const current = linesRef.current.find((line) => line.menuItemId === itemId)?.quantity ?? 0;
    const next = Math.min(Math.max(current + change, 0), MAX_QUANTITY);
    if (next === current) return;
    const item = menuItemById.get(itemId);
    if (change > 0 && item && reachedLimit(item, current)) return;

    void runMutation(
      setLineQuantity(linesRef.current, itemId, next),
      () => setSharedCartQuantity(itemId, next),
    );
  }, [menuItemById, reachedLimit, runMutation]);

  /** Huy ca gio chung cua ban (nut "Huy don" trong gio). */
  const clearCart = useCallback(() => {
    if (linesRef.current.length === 0) return;
    void runMutation([], clearSharedCart);
  }, [runMutation]);

  const totals = useMemo(() => ({
    totalCount: cart.reduce((sum, cartItem) => sum + cartItem.quantity, 0),
    totalPrice: cart.reduce(
      (sum, cartItem) => sum + cartItem.item.price * cartItem.quantity,
      0,
    ),
  }), [cart]);

  return {
    cart,
    ...totals,
    addToCart,
    updateQuantity,
    clearCart,
    syncCart,
  };
};
