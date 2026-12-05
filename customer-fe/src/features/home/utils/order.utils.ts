import type { CustomerOrder, CustomerOrderItem } from "../types/menu.type";

export const formatCurrency = (value: number) => new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2 }).format(value) + "đ";

export const formatOrderTime = (value?: string) => {
  if (!value) return "Just now";

  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "Just now";

  return new Intl.DateTimeFormat("en", {
    hour: "2-digit",
    minute: "2-digit",
    day: "2-digit",
    month: "short",
  }).format(date);
};

const normalizeStatus = (status?: string) => (status || "").trim().toLowerCase();

const NON_EDITABLE_ORDER_STATUSES = ["cooking", "ready", "served", "completed", "delivered"];
const CHECKOUT_READY_ORDER_STATUSES = ["ready", "served", "completed", "delivered"];

export const getStatusClasses = (status?: string) => {
  const normalized = normalizeStatus(status);

  if (normalized === "confirmed") return "bg-emerald-50 text-emerald-700 ring-emerald-100";
  if (normalized === "preparing" || normalized === "cooking") return "bg-amber-50 text-amber-700 ring-amber-100";
  if (normalized === "ready" || normalized === "served") return "bg-blue-50 text-blue-700 ring-blue-100";
  if (normalized === "cancelled" || normalized === "canceled") return "bg-red-50 text-red-700 ring-red-100";

  return "bg-app-muted text-stone-700 ring-border";
};

export const isDeletedOrderItem = (item: CustomerOrderItem) => (
  Boolean(item.isDeleted || item.deletedAt) ||
  ["deleted", "removed"].includes(normalizeStatus(item.status))
);

export const isCancelledOrderItem = (item: CustomerOrderItem) => (
  ["cancelled", "canceled"].includes(normalizeStatus(item.status))
);

export const isPayableOrderItem = (item: CustomerOrderItem) => (
  !isDeletedOrderItem(item) &&
  !isCancelledOrderItem(item) &&
  item.quantity > 0
);

export const getEffectiveOrderItemStatus = (item: CustomerOrderItem, order: CustomerOrder) => {
  const itemStatus = normalizeStatus(item.status);
  const orderStatus = normalizeStatus(order.status);

  if (isDeletedOrderItem(item)) return itemStatus || "deleted";
  if (isCancelledOrderItem(item)) return "cancelled";
  if (orderStatus === "served") return "served";

  return itemStatus || orderStatus || "pending";
};

export const isCheckoutReadyOrderItem = (item: CustomerOrderItem, order: CustomerOrder) => (
  isDeletedOrderItem(item) ||
  isCancelledOrderItem(item) ||
  CHECKOUT_READY_ORDER_STATUSES.includes(getEffectiveOrderItemStatus(item, order))
);

export const getVisibleOrderItems = (order: CustomerOrder) => (
  order.orderItems.filter((item) => !isDeletedOrderItem(item))
);

export const canEditCustomerOrder = (order: CustomerOrder) => (
  !order.isPaid &&
  getVisibleOrderItems(order).length > 0 &&
  !NON_EDITABLE_ORDER_STATUSES.includes(normalizeStatus(order.status)) &&
  getVisibleOrderItems(order).every((item) => (
    !NON_EDITABLE_ORDER_STATUSES.includes(getEffectiveOrderItemStatus(item, order))
  ))
);

export const getPayableOrderItems = (order: CustomerOrder) => (
  order.orderItems.filter(isPayableOrderItem)
);

export const getItemSubtotal = (order: CustomerOrder) => (
  getPayableOrderItems(order).reduce((sum, item) => sum + item.price * item.quantity, 0)
);

export const getOrderMoneySummary = (order: CustomerOrder) => {
  const items = getPayableOrderItems(order);
  const subtotal = items.reduce((sum, item) => sum + item.price * item.quantity, 0);
  const taxAmount = items.reduce((sum, item) => (
    sum + item.price * item.quantity * Math.max(item.taxRate || 0, 0) / 100
  ), 0);

  return {
    subtotal,
    taxAmount,
    total: subtotal + taxAmount,
  };
};

export const getOrdersMoneySummary = (orders: CustomerOrder[]) => (
  orders.reduce((summary, order) => {
    if (order.isPaid) return summary;

    const orderSummary = getOrderMoneySummary(order);

    return {
      subtotal: summary.subtotal + orderSummary.subtotal,
      taxAmount: summary.taxAmount + orderSummary.taxAmount,
      total: summary.total + orderSummary.total,
    };
  }, { subtotal: 0, taxAmount: 0, total: 0 })
);

export const canCheckoutOrders = (orders: CustomerOrder[]) => {
  const unpaidOrders = orders.filter((order) => !order.isPaid);
  const allItems = unpaidOrders.flatMap((order) => order.orderItems);
  const payableItems = allItems.filter(isPayableOrderItem);

  return payableItems.length > 0 && unpaidOrders.every((order) => (
    order.orderItems.every((item) => isCheckoutReadyOrderItem(item, order))
  ));
};
