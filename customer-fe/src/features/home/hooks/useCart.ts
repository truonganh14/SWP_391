import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useSocketContext } from "@/contexts/socket-ctx";
import { useSocketListener } from "@/hooks/useSocket";
import {
  addSharedCartItem,
  CART_UPDATED_EVENT,
  clearSharedCart,
  getCartErrorCode,
  getSharedCart,
  setSharedCartQuantity,
  toSharedCart,
  type SharedCart,
  type SharedCartLine,
} from "../services/cart.service";
import { logCustomerSocket } from "../services/customer-socket.service";
import type { ActiveOrderGuest, CartItem, MenuItem } from "../types/menu.type";

interface UseCartParams {
  tableId: string;
  actorId?: string;
  enabled: boolean;
  menuItems: MenuItem[];
  /** Ban hien tai cua phien, biet duoc moi lan tai gio. */
  onTable: (tableId: string) => void;
}

const ACTIVE_ORDER_GUEST_TTL = 2 * 60 * 1000;
const MAX_QUANTITY = 99;

const toastStyle = {
  background: "white",
  color: "var(--foreground)",
  border: "1px solid var(--border)",
  borderRadius: "12px",
  fontSize: "13px",
  fontWeight: "700",
};

const setLineQuantity = (lines: SharedCartLine[], menuItemId: string, quantity: number, addedBy?: string) => {
  if (quantity <= 0) return lines.filter((line) => line.menuItemId !== menuItemId);
  if (lines.some((line) => line.menuItemId === menuItemId)) {
    return lines.map((line) => (line.menuItemId === menuItemId ? { ...line, quantity } : line));
  }
  return [...lines, { menuItemId, quantity, addedBy }];
};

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
  const [activeOrderGuests, setActiveOrderGuests] = useState<ActiveOrderGuest[]>([]);
  const linesRef = useRef(lines);
  const onTableRef = useRef(onTable);
  useEffect(() => {
    onTableRef.current = onTable;
  });
  const pendingRef = useRef(0);
  const latestServerRef = useRef<SharedCart | null>(null);
  const orderingToastRef = useRef<Record<string, number>>({});

  const updateLines = useCallback((next: SharedCartLine[]) => {
    linesRef.current = next;
    setLines(next);
  }, []);

  useEffect(() => {
    const intervalId = window.setInterval(() => {
      const now = Date.now();
      setActiveOrderGuests((current) => current.filter((guest) => (
        now - new Date(guest.lastActiveAt).getTime() < ACTIVE_ORDER_GUEST_TTL
      )));
    }, 15000);

    return () => window.clearInterval(intervalId);
  }, []);

  const markGuestOrdering = useCallback((name: string | undefined) => {
    if (!name || name === actorId) return;

    const lastActiveAt = new Date().toISOString();
    const now = Date.now();
    const lastToastAt = orderingToastRef.current[name] ?? 0;

    if (now - lastToastAt > 20000) {
      orderingToastRef.current[name] = now;
      toast(t("orders.guestOrderingToast", { name }), { style: toastStyle });
    }

    setActiveOrderGuests((current) => {
      const existing = current.find((guest) => guest.name === name);
      if (existing) {
        return current.map((guest) => (
          guest.name === name ? { ...guest, lastActiveAt } : guest
        ));
      }

      return [...current, { name, lastActiveAt }];
    });
  }, [actorId, t]);

  /** Nhan ban gio tu server (response hoac socket); bo qua ban cu hon ban dang co. */
  const applyServerCart = useCallback((next: SharedCart) => {
    const latest = latestServerRef.current;
    if (latest && latest.sessionId === next.sessionId && next.version < latest.version) return;
    latestServerRef.current = next;
    if (pendingRef.current > 0) return;
    updateLines(next.items);
  }, [updateLines]);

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
      toast.error(t(code === "MENU_ITEM_SOLD_OUT" ? "cart.itemSoldOut" : "cart.syncError"), { style: toastStyle });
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

  useSocketListener<unknown>(CART_UPDATED_EVENT, (payload) => {
    if (!enabled) return;
    const next = toSharedCart(payload);
    logCustomerSocket("cart:updated", next);
    // Chi bao "dang chon mon" khi khach khac them mon (khong phai khi dat mon / xoa).
    if (next.updatedBy && next.updatedBy !== actorId && totalQuantity(next.items) > totalQuantity(linesRef.current)) {
      markGuestOrdering(next.updatedBy);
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

  const addToCart = useCallback((item: MenuItem) => {
    if (item.isSoldOut) {
      toast.error(t("menu.soldOutCannotOrder", { name: item.name }), { style: toastStyle });
      return;
    }

    const current = linesRef.current.find((line) => line.menuItemId === item.id)?.quantity ?? 0;
    if (current >= MAX_QUANTITY) return;

    void runMutation(
      setLineQuantity(linesRef.current, item.id, current + 1, actorId),
      () => addSharedCartItem(item.id, 1),
    ).then((ok) => {
      if (!ok) return;
      toast.success(t("cart.addedToOrder", { name: item.name }), {
        style: {
          background: "var(--primary)",
          color: "var(--primary-foreground)",
          borderRadius: "12px",
          fontSize: "13px",
          fontWeight: "600",
        },
        iconTheme: {
          primary: "var(--primary-foreground)",
          secondary: "var(--primary)",
        },
      });
    });
  }, [actorId, runMutation, t]);

  const updateQuantity = useCallback((itemId: string, change: number) => {
    const current = linesRef.current.find((line) => line.menuItemId === itemId)?.quantity ?? 0;
    const next = Math.min(Math.max(current + change, 0), MAX_QUANTITY);
    if (next === current) return;

    void runMutation(
      setLineQuantity(linesRef.current, itemId, next, actorId),
      () => setSharedCartQuantity(itemId, next),
    );
  }, [actorId, runMutation]);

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
    activeOrderGuests,
    addToCart,
    updateQuantity,
    clearCart,
    syncCart,
  };
};
