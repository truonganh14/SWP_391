import { useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate } from "react-router-dom";

import { URL } from "@/shared/constants";
import { useGuestApp } from "@/shared/useGuestApp";
import { createCustomerOrder } from "@/features/orders/order.service";
import { getCartErrorCode, getCartErrorMessage } from "./cart.service";

/** Dat mon (WF4): nut "Dat mon" o trang Gio hang. Xong thi tai lai thuc don, gio, don va sang trang Don hang. */
export const usePlaceOrder = () => {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const { session, cart, orders, guest, menu } = useGuestApp();
  const [placingOrder, setPlacingOrder] = useState(false);

  // Nut Dat mon: gui don, het mon / het phan thi bao ro ten mon va tai lai thuc don
  const placeOrder = async (note?: string) => {
    if (cart.cart.length === 0 || placingOrder) return;

    setPlacingOrder(true);
    try {
      const orderNote = note?.trim() || undefined;

      await createCustomerOrder(session.restaurantId, session.branchId, {
        note: orderNote,
        orderItems: cart.cart.map((cartItem) => ({
          menuItemId: cartItem.item.id,
          quantity: cartItem.quantity,
          note: orderNote,
          createdBy: guest.session?.name || "Guest",
        })),
      });

      toast.success(t("cart.placedSuccess"), {
        style: {
          background: "var(--success)",
          color: "var(--success-foreground)",
        },
      });
      menu.refresh();
      await cart.syncCart();
      await orders.loadOrders();
      navigate({ pathname: URL.Orders, search: location.search });
    } catch (error) {
      console.warn("Failed to place customer order", error);
      const code = getCartErrorCode(error);
      if (code === "MENU_ITEM_SOLD_OUT") {
        // Co mon vua het: tai lai thuc don de gio hien chu "Het mon" o dung mon do.
        toast.error(t("cart.removeSoldOut"));
        menu.refresh();
      } else if (code === "MENU_ITEM_INSUFFICIENT_STOCK") {
        // BR5-38: ban khac vua dat het phan. Backend bao ten mon va so phan con lai (tieng Viet).
        const message = getCartErrorMessage(error);
        toast.error(i18n.language.startsWith("vi") && message ? message : t("menu.notEnoughLeft"));
        menu.refresh();
      } else {
        toast.error(t("cart.placeError"));
      }
    } finally {
      setPlacingOrder(false);
    }
  };

  return { placingOrder, placeOrder };
};
