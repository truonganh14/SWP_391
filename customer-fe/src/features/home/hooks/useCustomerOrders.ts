// WF4 - Tai danh sach don cua ban va tu tai lai khi co su kien socket ve don.
import { useCallback, useEffect, useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useSocketListener } from "@/hooks/useSocket";
import { CUSTOMER_SOCKET_EVENTS, ORDER_CHANGED_EVENTS } from "../services/customer-socket.service";
import { getCustomerOrders } from "../services/order.service";
import type { CustomerOrder } from "../types/menu.type";

export const useCustomerOrders = (
  tableId: string,
  enabled: boolean,
  options: { onOrderCreated?: () => void } = {},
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
      setOrders(await getCustomerOrders(tableId));
    } catch (error) {
      // 401/403: phien khach het han, api.ts tu dang xuat nen khong bao loi them.
      const status = (error as { response?: { status?: number } }).response?.status;
      if (status !== 401 && status !== 403) toast.error(t("orders.loadError"));
    } finally {
      setOrdersLoading(false);
    }
  }, [enabled, tableId, t]);

  useEffect(() => {
    void loadOrders();
  }, [loadOrders]);

  // Server chi gui su kien don vao phong cua phien khach nay, nen nhan duoc la tai lai.
  useSocketListener(ORDER_CHANGED_EVENTS, (_data, eventName) => {
    if (!enabled) return;
    if (eventName === CUSTOMER_SOCKET_EVENTS.orderCreate) options.onOrderCreated?.();
    void loadOrders();
  });

  return { orders, ordersLoading, loadOrders };
};
