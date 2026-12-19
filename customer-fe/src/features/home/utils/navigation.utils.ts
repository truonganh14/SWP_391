import type { CustomerSession } from "../context/home-feature.context";

/** Giu du nha hang, chi nhanh, phong, ban tren URL khi chuyen trang (F5 khong mat ban). */
export const getSessionSearch = (session: CustomerSession, currentSearch: string) => {
  const search = new URLSearchParams(currentSearch);
  search.set("restaurantId", session.restaurantId);
  search.set("branchId", session.branchId);
  search.set("roomId", session.roomId);
  search.set("tableId", session.tableId);
  return "?" + search.toString();
};
