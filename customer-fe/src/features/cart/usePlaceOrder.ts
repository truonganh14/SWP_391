import { useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate } from "react-router-dom";

import { URL } from "@/shared/constants";
import { useHomeFeature } from "@/shared/useHomeFeature";
import { createCustomerOrder } from "@/features/orders/order.service";
import { getCartErrorCode } from "./cart.service";

/** Dat mon (WF4): nut "Dat mon" o trang Gio hang. Xong thi tai lai thuc don, gio, don va sang trang Don hang. */
export const usePlaceOrder = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const { session, cart, orders, guest, menu } = useHomeFeature();
  const [placingOrder, setPlacingOrder] = useState(false);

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
      if (getCartErrorCode(error) === "MENU_ITEM_SOLD_OUT") {
        // Co mon vua het: tai lai thuc don de gio hien chu "Het mon" o dung mon do.
        toast.error(t("cart.removeSoldOut"));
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
