import { useCallback, useEffect, useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useSocketListener } from "@/hooks/useSocket";
import {
  CUSTOMER_SOCKET_EVENTS,
  isPayloadForTable,
  type CustomerOrderSocketPayload,
} from "../services/customer-socket.service";
import { getCustomerOrders } from "../services/order.service";
import type { CustomerOrder } from "../types/menu.type";

const getErrorStatus = (error: unknown) => (
  typeof error === "object" &&
  error !== null &&
  "response" in error &&
  typeof (error as { response?: { status?: unknown } }).response?.status === "number"
    ? (error as { response: { status: number } }).response.status
    : undefined
);

interface UseCustomerOrdersOptions {
  onOrderCreated?: () => void;
  syncOnOrderPaid?: boolean;
}

const useCustomerOrderSyncEvent = (
  eventName: string,
  tableId: string,
  enabled: boolean,
  loadOrders: () => Promise<void>,
  onSync?: () => void,
) => {
  useSocketListener<CustomerOrderSocketPayload>(eventName, (payload) => {
    if (!enabled || !isPayloadForTable(payload, tableId)) return;
    onSync?.();
    void loadOrders();
  });
};

export const useCustomerOrders = (
  tableId: string,
  enabled: boolean,
  options: UseCustomerOrdersOptions = {},
) => {
  const { t } = useTranslation();
  const [orders, setOrders] = useState<CustomerOrder[]>([]);
  const [ordersLoading, setOrdersLoading] = useState(false);

  const loadOrders = useCallback(async () => {
    if (!enabled) {
      setOrders([]);
      return;
    }

    setOrdersLoading(true);
    try {
      const data = await getCustomerOrders(tableId);
      setOrders(data);
    } catch (error) {
      const status = getErrorStatus(error);
      console.warn("Failed to fetch customer orders", error);
      if (status !== 401 && status !== 403) {
        toast.error(t("orders.loadError"));
      }
    } finally {
      setOrdersLoading(false);
    }
  }, [enabled, tableId, t]);

  useEffect(() => {
    if (!enabled) {
      setOrders([]);
      setOrdersLoading(false);
      return;
    }

    void loadOrders();
  }, [enabled, loadOrders]);

  useCustomerOrderSyncEvent(
    CUSTOMER_SOCKET_EVENTS.orderCreate,
    tableId,
    enabled,
    loadOrders,
    options.onOrderCreated,
  );
  useCustomerOrderSyncEvent(CUSTOMER_SOCKET_EVENTS.orderUpdate, tableId, enabled, loadOrders);
  useCustomerOrderSyncEvent(CUSTOMER_SOCKET_EVENTS.orderConfirm, tableId, enabled, loadOrders);
  useCustomerOrderSyncEvent(CUSTOMER_SOCKET_EVENTS.orderCancel, tableId, enabled, loadOrders);
  useCustomerOrderSyncEvent(CUSTOMER_SOCKET_EVENTS.orderStatus, tableId, enabled, loadOrders);
  useCustomerOrderSyncEvent(
    CUSTOMER_SOCKET_EVENTS.orderPaid,
    tableId,
    enabled && options.syncOnOrderPaid !== false,
    loadOrders,
  );
  useCustomerOrderSyncEvent(CUSTOMER_SOCKET_EVENTS.staffCall, tableId, enabled, loadOrders);
  useCustomerOrderSyncEvent(CUSTOMER_SOCKET_EVENTS.orderItemDeleted, tableId, enabled, loadOrders);

  return {
    orders,
    ordersLoading,
    loadOrders,
  };
};
