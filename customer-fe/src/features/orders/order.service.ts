// WF4 - Goi API don hang cua khach. Backend: CustomerController -> CustomerOrderService.
import { apiClient } from "@/shared/api";
import type { CustomerOrder, CustomerOrderItem } from "@/shared/types";

interface CreateOrderPayload {
  note?: string;
  orderItems: { menuItemId: string; quantity: number; note?: string; createdBy: string }[];
}

export interface UpdateOrderPayload {
  orderItems: { orderItemId: string; quantity?: number; note?: string; updatedBy: string }[];
}

/** Dang du lieu backend tra ve (OrderItem / Order trong package com.dineaura.order). */
interface ApiOrderItem {
  id: string;
  menuItemId: string;
  nameSnapshot: string;
  priceSnapshot: number;
  taxRateSnapshot?: number;
  quantity: number;
  note?: string;
  status: string;
  createdBy?: string;
  receivedAt?: string | null;
}

interface ApiOrder {
  id: string;
  tableId: string;
  note?: string;
  isPaid: boolean;
  subtotal: number;
  taxAmount: number;
  total: number;
  createdAt?: string;
  updatedAt?: string;
  orderItems: ApiOrderItem[];
}

// Doi du lieu mon tu API sang kieu cua app
const toItem = (item: ApiOrderItem): CustomerOrderItem => ({
  id: item.id,
  menuItemId: item.menuItemId,
  name: item.nameSnapshot,
  quantity: item.quantity,
  price: item.priceSnapshot,
  taxRate: item.taxRateSnapshot ?? 0,
  note: item.note ?? "",
  status: item.status,
  createdBy: item.createdBy,
  receivedAt: item.receivedAt ?? null,
});

// Doi du lieu don tu API sang kieu cua app
const toOrder = (order: ApiOrder): CustomerOrder => ({
  ...order,
  createdBy: order.orderItems.find((item) => item.createdBy)?.createdBy,
  orderItems: order.orderItems.map(toItem),
});

/** POST /customer/orders/{restaurantId}/{branchId} - dat mon tu gio hang. */
export const createCustomerOrder = async (restaurantId: string, branchId: string, payload: CreateOrderPayload) => {
  await apiClient.post("/customer/orders/" + restaurantId + "/" + branchId, payload);
};

/** GET /customer/orders/{tableId} - cac don cua ban trong phien hien tai. */
export const getCustomerOrders = async (tableId: string): Promise<CustomerOrder[]> => {
  const response = await apiClient.get<{ data: { order: ApiOrder[] } | null }>("/customer/orders/" + tableId);
  return (response.data.data?.order ?? []).map(toOrder);
};

/** PUT /customer/orders/{orderId} - giam so luong / sua ghi chu mon chua nau. */
export const updateCustomerOrder = async (orderId: string, payload: UpdateOrderPayload) => {
  await apiClient.put("/customer/orders/" + orderId, payload);
};

/** Huy mon chua nau: PUT /customer/orders/{orderId} voi so luong 0 (backend xoa mem, mon thanh "cancelled"). */
export const deleteCustomerOrderItem = async (orderId: string, orderItemId: string, updatedBy: string) => {
  await updateCustomerOrder(orderId, { orderItems: [{ orderItemId, quantity: 0, updatedBy }] });
};

/** PUT /customer/orders/items/{orderItemId}/received - khach xac nhan da nhan mon da mang ra (BR4-21). */
export const markOrderItemReceived = async (orderItemId: string) => {
  await apiClient.put("/customer/orders/items/" + orderItemId + "/received");
};
