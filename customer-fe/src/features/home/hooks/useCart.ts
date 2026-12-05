import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useSocketEmitter, useSocketListener } from "@/hooks/useSocket";
import {
  CUSTOMER_SOCKET_EVENTS,
  getSocketPayloadActor,
  getSocketPayloadOrderItemId,
  getSocketPayloadQuantity,
  isPayloadForTable,
  logCustomerSocket,
  type CustomerOrderItemCreatePayload,
  type CustomerOrderItemSocketPayload,
  type CustomerOrderItemUpdatePayload,
} from "../services/customer-socket.service";
import type { ActiveOrderGuest, CartItem, MenuItem } from "../types/menu.type";

interface UseCartParams {
  tableId: string;
  actorId?: string;
  enabled: boolean;
  menuItems: MenuItem[];
}

const changeCartQuantity = (
  cart: CartItem[],
  item: MenuItem,
  change: number,
) => {
  const existing = cart.find((cartItem) => cartItem.item.id === item.id);

  if (existing) {
    return cart
      .map((cartItem) =>
        cartItem.item.id === item.id
          ? { ...cartItem, quantity: cartItem.quantity + change }
          : cartItem,
      )
      .filter((cartItem) => cartItem.quantity > 0);
  }

  return change > 0 ? [...cart, { item, quantity: change }] : cart;
};

const ACTIVE_ORDER_GUEST_TTL = 2 * 60 * 1000;

const setCartQuantity = (
  cart: CartItem[],
  item: MenuItem,
  quantity: number,
) => {
  if (quantity <= 0) {
    return cart.filter((cartItem) => cartItem.item.id !== item.id);
  }

  const existing = cart.find((cartItem) => cartItem.item.id === item.id);

  if (existing) {
    return cart.map((cartItem) =>
      cartItem.item.id === item.id ? { ...cartItem, quantity } : cartItem,
    );
  }

  return [...cart, { item, quantity }];
};

export const useCart = ({
  tableId,
  actorId,
  enabled,
  menuItems,
}: UseCartParams) => {
  const { t } = useTranslation();
  const { emit } = useSocketEmitter();
  const [cart, setCart] = useState<CartItem[]>([]);
  const [activeOrderGuests, setActiveOrderGuests] = useState<ActiveOrderGuest[]>([]);
  const cartRef = useRef(cart);
  const orderingToastRef = useRef<Record<string, number>>({});

  useEffect(() => {
    cartRef.current = cart;
  }, [cart]);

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
      toast(t("orders.guestOrderingToast", { name }), {
        style: {
          background: "white",
          color: "var(--foreground)",
          border: "1px solid var(--border)",
          borderRadius: "12px",
          fontSize: "13px",
          fontWeight: "700",
        },
      });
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

  const menuItemById = useMemo(() => (
    new Map(menuItems.map((item) => [item.id, item]))
  ), [menuItems]);

  const emitOrderItemCreate = useCallback((orderItemId: string, quantity: number) => {
    if (!enabled) return;

    emit<CustomerOrderItemCreatePayload>(CUSTOMER_SOCKET_EVENTS.orderItemCreate, {
      tableId,
      orderItemId,
      quantity,
      createdBy: actorId,
    });
  }, [actorId, emit, enabled, tableId]);

  const emitOrderItemUpdate = useCallback((orderItemId: string, quantity: number) => {
    if (!enabled) return;

    emit<CustomerOrderItemUpdatePayload>(CUSTOMER_SOCKET_EVENTS.orderItemUpdate, {
      tableId,
      orderItemId,
      quantity,
      updatedBy: actorId,
    });
  }, [actorId, emit, enabled, tableId]);

  const addToCart = useCallback((item: MenuItem) => {
    if (item.isSoldOut) {
      toast.error(t("menu.soldOutCannotOrder", { name: item.name }), {
        style: {
          background: "white",
          color: "var(--foreground)",
          border: "1px solid var(--border)",
          borderRadius: "12px",
          fontSize: "13px",
          fontWeight: "700",
        },
      });
      return;
    }

    setCart((prev) => changeCartQuantity(prev, item, 1));
    emitOrderItemCreate(item.id, 1);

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
  }, [emitOrderItemCreate, t]);

  const updateQuantity = useCallback((itemId: string, change: number) => {
    const currentQuantity = cartRef.current.find((cartItem) => cartItem.item.id === itemId)?.quantity ?? 0;
    const nextQuantity = Math.max(currentQuantity + change, 0);

    setCart((prev) =>
      prev
        .map((cartItem) => {
          if (cartItem.item.id !== itemId) return cartItem;
          return { ...cartItem, quantity: cartItem.quantity + change };
        })
        .filter((cartItem) => cartItem.quantity > 0),
    );
    emitOrderItemUpdate(itemId, nextQuantity);
  }, [emitOrderItemUpdate]);

  const clearCart = useCallback(() => setCart([]), []);

  useSocketListener<CustomerOrderItemSocketPayload>(
    CUSTOMER_SOCKET_EVENTS.orderItemCreated,
    (payload) => {
      const actor = getSocketPayloadActor(payload);
      if (!enabled || !isPayloadForTable(payload, tableId) || actor === actorId) return;

      markGuestOrdering(actor);
      const itemId = getSocketPayloadOrderItemId(payload);
      const item = menuItemById.get(itemId);
      if (!item) {
        logCustomerSocket("unknown menu item from order-item:created", { itemId, payload });
        return;
      }

      setCart((prev) => changeCartQuantity(prev, item, getSocketPayloadQuantity(payload) || 1));
    },
  );

  useSocketListener<CustomerOrderItemSocketPayload>(
    CUSTOMER_SOCKET_EVENTS.orderItemUpdated,
    (payload) => {
      const actor = getSocketPayloadActor(payload);
      if (!enabled || !isPayloadForTable(payload, tableId) || actor === actorId) return;

      markGuestOrdering(actor);
      const itemId = getSocketPayloadOrderItemId(payload);
      const item = menuItemById.get(itemId);
      if (!item) {
        logCustomerSocket("unknown menu item from order-item:updated", { itemId, payload });
        return;
      }

      setCart((prev) => setCartQuantity(prev, item, getSocketPayloadQuantity(payload)));
    },
  );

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
  };
};
