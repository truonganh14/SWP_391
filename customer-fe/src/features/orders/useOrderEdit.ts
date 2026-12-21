import { useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useGuestApp } from "@/shared/useGuestApp";
import { deleteCustomerOrderItem, updateCustomerOrder, type UpdateOrderPayload } from "./order.service";

/** Sua don (WF4): nut "Luu" va nut thung rac trong EditOrderDialog. */
export function useOrderEdit() {
  const { t } = useTranslation();
  const { menu, orders } = useGuestApp();
  const [updatingOrderId, setUpdatingOrderId] = useState<string | null>(null);
  const [deletingOrderItemId, setDeletingOrderItemId] = useState<string | null>(null);

  /** Chay 1 thao tac sua don: chan bam 2 lan, tai lai don, bao toast. */
  const runOrderEdit = async (
    setBusy: (id: string | null) => void,
    busyId: string,
    action: () => Promise<void>,
    successKey: string,
    errorKey: string,
  ) => {
    setBusy(busyId);
    try {
      await action();
      menu.refresh();
      await orders.loadOrders();
      toast.success(t(successKey));
      return true;
    } catch (error) {
      console.warn(errorKey, error);
      toast.error(t(errorKey));
      return false;
    } finally {
      setBusy(null);
    }
  };

  // Goi API luu sua don
  const updateOrder = (orderId: string, payload: UpdateOrderPayload) => (
    updatingOrderId ? Promise.resolve(false) : runOrderEdit(setUpdatingOrderId, orderId,
      () => updateCustomerOrder(orderId, payload), "orders.updateSuccess", "orders.updateError")
  );

  // Goi API xoa 1 mon trong don
  const deleteOrderItem = (orderId: string, orderItemId: string, updatedBy: string) => (
    deletingOrderItemId ? Promise.resolve(false) : runOrderEdit(setDeletingOrderItemId, orderItemId,
      () => deleteCustomerOrderItem(orderId, orderItemId, updatedBy), "orders.deleteItemSuccess", "orders.deleteItemError")
  );

  return { updatingOrderId, deletingOrderItemId, updateOrder, deleteOrderItem };
}
