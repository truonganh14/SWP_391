import { useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { createCustomerOrder } from "../services/order.service";
import type { CartItem } from "../types/menu.type";

interface UsePlaceOrderParams {
  restaurantId: string;
  branchId: string;
  tableId: string;
  createdBy: string;
  cart: CartItem[];
  onOrderPlaced: () => Promise<void> | void;
}

export const usePlaceOrder = ({
  restaurantId,
  branchId,
  tableId,
  createdBy,
  cart,
  onOrderPlaced,
}: UsePlaceOrderParams) => {
  const { t } = useTranslation();
  const [placingOrder, setPlacingOrder] = useState(false);

  const placeOrder = async (note?: string) => {
    if (cart.length === 0 || placingOrder) return;

    setPlacingOrder(true);
    try {
      const orderNote = note?.trim() || undefined;

      await createCustomerOrder(restaurantId, branchId, {
        tableId,
        note: orderNote,
        orderItems: cart.map((cartItem) => ({
          menuItemId: cartItem.item.id,
          quantity: cartItem.quantity,
          note: orderNote,
          createdBy,
        })),
      });

      toast.success(t("cart.placedSuccess"), {
        style: {
          background: "var(--success)",
          color: "var(--success-foreground)",
        },
      });
      await onOrderPlaced();
    } catch (error) {
      console.warn("Failed to place customer order", error);
      toast.error(t("cart.placeError"));
    } finally {
      setPlacingOrder(false);
    }
  };

  return {
    placingOrder,
    placeOrder,
  };
};
