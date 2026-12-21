import type { CustomerOrder, Table } from "./types";
import type { CustomerSession } from "./useGuestApp";

// Trang thai mon giong backend (OrderItemStatus.java):
// pending -> confirmed -> cooking -> ready -> served, hoac cancelled.

// Dinh dang tien VND
export const formatCurrency = (value: number) => new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2 }).format(value) + "đ";

/** Ngay gio hien tren don, theo ngon ngu khach chon; khong co gio thi tra chuoi rong. */
export const formatOrderTime = (language: string, value?: string) => (value
  ? new Intl.DateTimeFormat(language.startsWith("vi") ? "vi-VN" : "en-US", {
    day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit",
  }).format(new Date(value))
  : "");

/** Mon chua nau thi khach con sua / xoa duoc. */
export const isEditableItemStatus = (status: string) => status === "pending" || status === "confirmed";

/** Mau nhan trang thai mon. */
export const getStatusClasses = (status: string) => {
  if (status === "confirmed") return "bg-emerald-50 text-emerald-700 ring-emerald-100";
  if (status === "cooking") return "bg-amber-50 text-amber-700 ring-amber-100";
  if (status === "ready" || status === "served") return "bg-blue-50 text-blue-700 ring-blue-100";
  if (status === "cancelled") return "bg-red-50 text-red-700 ring-red-100";
  return "bg-app-muted text-stone-700 ring-border";
};

/** Don con it nhat 1 mon chua nau va chua thanh toan thi hien nut "Sua don". */
export const canEditCustomerOrder = (order: CustomerOrder) => (
  !order.isPaid && order.orderItems.some((item) => isEditableItemStatus(item.status))
);

/** Tong tien cac don chua thanh toan (backend da tinh san, bo qua mon huy). */
export const getOrdersTotal = (orders: CustomerOrder[]) => (
  orders.reduce((sum, order) => (order.isPaid ? sum : sum + order.total), 0)
);

/** Chi cho thanh toan khi moi mon (tru mon huy) da nau xong hoac da mang ra. */
export const canCheckoutOrders = (orders: CustomerOrder[]) => {
  const items = orders.filter((order) => !order.isPaid)
    .flatMap((order) => order.orderItems)
    .filter((item) => item.status !== "cancelled");
  return items.length > 0 && items.every((item) => item.status === "ready" || item.status === "served");
};

/** Giu du nha hang, chi nhanh, phong, ban tren URL khi chuyen trang (F5 khong mat ban). */
export const getSessionSearch = (session: CustomerSession, currentSearch: string) => {
  const search = new URLSearchParams(currentSearch);
  search.set("restaurantId", session.restaurantId);
  search.set("branchId", session.branchId);
  search.set("roomId", session.roomId);
  search.set("tableId", session.tableId);
  return "?" + search.toString();
};

/** "Tang 1 · Ban 5", hoac chu "dang tai" / "khong ro ban". */
export const getTableLabel = (table: Table, t: (key: string) => string) => {
  if (table.tableName === "Loading table...") return t("header.loadingTable");
  if (table.tableName === "Unknown table") return t("header.unknownTable");
  return [table.roomName, table.tableName].filter(Boolean).join(" · ");
};
