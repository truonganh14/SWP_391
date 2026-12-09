import { apiClient } from "@/services/api";
import type { CustomerOrder, CustomerOrderItem } from "../types/menu.type";

interface CreateOrderItemPayload {
  menuItemId: string;
  quantity: number;
  note?: string;
  createdBy: string;
}

interface CreateOrderPayload {
  tableId: string;
  note?: string;
  orderItems: CreateOrderItemPayload[];
}

export interface UpdateOrderItemPayload {
  orderItemId: string;
  quantity: number;
  note: string;
  updatedBy: string;
}

export interface UpdateOrderPayload {
  orderItems: UpdateOrderItemPayload[];
}

interface OrderApiItem {
  _id?: string;
  id?: string;
  orderItemId?: string;
  menuItemId?: string;
  menuItem?: {
    _id?: string;
    id?: string;
    name?: string;
    title?: string;
    image?: string;
    imageUrl?: string;
    thumbnail?: string;
    images?: string[];
    price?: number | string;
    taxRate?: number | string;
  };
  name?: string;
  title?: string;
  menuItemName?: string;
  nameSnapshot?: string;
  image?: string;
  imageUrl?: string;
  thumbnail?: string;
  images?: string[];
  quantity?: number | string;
  price?: number | string;
  priceSnapshot?: number | string;
  taxRate?: number | string;
  taxRateSnapshot?: number | string;
  note?: string;
  status?: string;
  isDeleted?: boolean;
  deletedAt?: string;
  createdBy?: string;
  createdAt?: string;
  updatedAt?: string;
}

interface OrderApiRecord {
  _id?: string;
  id?: string;
  orderId?: string;
  tableId?: string;
  table?: { _id?: string; id?: string; name?: string; number?: string | number };
  priority?: number;
  note?: string;
  createdBy?: string;
  status?: string;
  isPaid?: boolean;
  subtotal?: number | string;
  taxAmount?: number | string;
  total?: number | string;
  createdAt?: string;
  updatedAt?: string;
  orderItems?: OrderApiItem[];
  items?: OrderApiItem[];
}

interface OrderApiData {
  orders?: OrderApiRecord[];
  order?: OrderApiRecord | OrderApiRecord[];
}

interface OrderApiEnvelope {
  data?: OrderApiRecord | OrderApiRecord[] | OrderApiData;
  orders?: OrderApiRecord[];
  order?: OrderApiRecord | OrderApiRecord[];
}

const toText = (...values: unknown[]) => {
  for (const value of values) {
    if (typeof value === "string" && value.trim()) return value.trim();
    if (typeof value === "number") return String(value);
  }
  return "";
};

const toNumber = (value: unknown) => {
  if (typeof value === "number") return value;
  if (typeof value === "string") {
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : 0;
  }
  return 0;
};

const isOrderData = (value: unknown): value is OrderApiData => (
  typeof value === "object" &&
  value !== null &&
  ("orders" in value || "order" in value)
);

const normalizeOrderList = (value: OrderApiRecord | OrderApiRecord[] | undefined): OrderApiRecord[] => {
  if (!value) return [];
  return Array.isArray(value) ? value : [value];
};

const extractOrders = (payload: OrderApiEnvelope | OrderApiRecord[] | OrderApiRecord): OrderApiRecord[] => {
  if (Array.isArray(payload)) return payload;
  if ("data" in payload && payload.data) {
    if (Array.isArray(payload.data)) return payload.data;
    if (isOrderData(payload.data)) {
      if (Array.isArray(payload.data.orders)) return payload.data.orders;
      return normalizeOrderList(payload.data.order);
    }
    return [payload.data as OrderApiRecord];
  }
  if ("orders" in payload && Array.isArray(payload.orders)) return payload.orders;
  if ("order" in payload) return normalizeOrderList(payload.order);
  return [];
};

const normalizeOrderItem = (item: OrderApiItem, index: number): CustomerOrderItem => {
  const menuItem = item.menuItem;

  return {
    id: toText(item.id, item._id, item.orderItemId) || "order-item-" + index,
    menuItemId: toText(item.menuItemId, menuItem?._id, menuItem?.id),
    name: toText(item.nameSnapshot, item.name, item.title, item.menuItemName, menuItem?.name, menuItem?.title) || "Menu item",
    image: toText(item.image, item.imageUrl, item.thumbnail, item.images?.[0], menuItem?.image, menuItem?.imageUrl, menuItem?.thumbnail, menuItem?.images?.[0]),
    quantity: toNumber(item.quantity) || 1,
    price: toNumber(item.priceSnapshot ?? item.price ?? menuItem?.price),
    taxRate: toNumber(item.taxRateSnapshot ?? item.taxRate ?? menuItem?.taxRate),
    note: toText(item.note),
    status: item.status,
    isDeleted: item.isDeleted,
    deletedAt: item.deletedAt,
    createdBy: toText(item.createdBy),
    createdAt: item.createdAt,
    updatedAt: item.updatedAt,
  };
};

const normalizeOrder = (order: OrderApiRecord, index: number): CustomerOrder => {
  const items = (order.orderItems ?? order.items ?? []).map(normalizeOrderItem);

  return {
    id: toText(order.id, order._id, order.orderId) || "order-" + index,
    tableId: toText(order.tableId, order.table?._id, order.table?.id, order.table?.number, order.table?.name),
    priority: order.priority,
    note: toText(order.note),
    createdBy: toText(order.createdBy) || items.find((item) => item.createdBy)?.createdBy,
    status: order.status,
    isPaid: order.isPaid,
    subtotal: toNumber(order.subtotal),
    taxAmount: toNumber(order.taxAmount),
    total: toNumber(order.total),
    createdAt: order.createdAt,
    updatedAt: order.updatedAt,
    orderItems: items,
  };
};

export const createCustomerOrder = async (
  restaurantId: string,
  branchId: string,
  payload: CreateOrderPayload,
): Promise<CustomerOrder | null> => {
  const response = await apiClient.post<OrderApiEnvelope | OrderApiRecord>(
    "/customer/orders/" + restaurantId + "/" + branchId,
    payload,
  );
  return extractOrders(response.data).map(normalizeOrder)[0] ?? null;
};

export const getCustomerOrders = async (tableId: string): Promise<CustomerOrder[]> => {
  const response = await apiClient.get<OrderApiEnvelope | OrderApiRecord[]>(
    "/customer/orders/" + tableId,
  );
  return extractOrders(response.data).map(normalizeOrder);
};

export const updateCustomerOrder = async (
  orderId: string,
  payload: UpdateOrderPayload,
): Promise<CustomerOrder | null> => {
  const response = await apiClient.put<OrderApiEnvelope | OrderApiRecord>(
    "/customer/orders/" + orderId,
    payload,
  );
  return extractOrders(response.data).map(normalizeOrder)[0] ?? null;
};

export const deleteCustomerOrderItem = async (orderItemId: string): Promise<void> => {
  await apiClient.delete("/customer/orders/orderItem/" + orderItemId);
};
