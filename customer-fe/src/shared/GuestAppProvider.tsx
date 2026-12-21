import { useCallback, useEffect, useMemo, useState, type ReactNode } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate } from "react-router-dom";

import { useCart } from "@/features/cart/useCart";
import { useCustomerGuestAuth } from "@/features/guest/useCustomerGuestAuth";
import { useCustomerOrders } from "@/features/orders/useCustomerOrders";
import { useMenuCatalog } from "@/features/menu/useMenuCatalog";
import { URL, DEFAULT_BRANCH_ID, DEFAULT_RESTAURANT_ID, DEFAULT_ROOM_ID, DEFAULT_TABLE_ID } from "./constants";
import { useSocketListener, CUSTOMER_SOCKET_EVENTS, type SessionMovedPayload } from "./socket";
import { useRestaurantBranch } from "./useRestaurantBranch";
import { getSessionSearch } from "./utils";
import { GuestAppContext, type CustomerSession, type GuestAppValue } from "./useGuestApp";

const defaultSession: CustomerSession = {
  restaurantId: DEFAULT_RESTAURANT_ID,
  branchId: DEFAULT_BRANCH_ID,
  roomId: DEFAULT_ROOM_ID,
  tableId: DEFAULT_TABLE_ID,
  table: {
    roomId: DEFAULT_ROOM_ID,
    roomName: "Loading room...",
    tableId: DEFAULT_TABLE_ID,
    tableName: "Loading table...",
    capacity: 0,
    isAvailable: false,
  },
  tableLoading: true,
};

// Kho du lieu chung app khach: ban, gio, thuc don, don, nghe chuyen ban
export function GuestAppProvider({ children }: { children: ReactNode }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const [session, setSession] = useState<CustomerSession>(defaultSession);
  const guest = useCustomerGuestAuth();
  // Ban cu cua phien trong lan mo trang nay: bam Back ve link cu thi dua lai sang ban hien tai.
  const [leftTables, setLeftTables] = useState<string[]>([]);
  const guestTableId = guest.session?.tableId;
  const { moveToTable } = guest;

  // Staff chuyen ban: doi sang ban moi, giu nguyen phien
  const followTable = useCallback((tableId: string, fromTableId = guestTableId) => {
    if (!fromTableId || fromTableId === tableId) return;
    setLeftTables((current) => [...current.filter((id) => id !== tableId && id !== fromTableId), fromTableId]);
    moveToTable(tableId);
  }, [guestTableId, moveToTable]);

  useEffect(() => {
    const search = new URLSearchParams(location.search);
    const urlTableId = search.get("tableId") || search.get("table");
    if (!guestTableId || !urlTableId || urlTableId === guestTableId || !leftTables.includes(urlTableId)) return;
    for (const old of ["table", "room", "roomId"]) search.delete(old);
    search.set("tableId", guestTableId);
    navigate({ pathname: location.pathname, search: "?" + search.toString() }, { replace: true, state: location.state });
  }, [guestTableId, leftTables, location, navigate]);

  useSocketListener<SessionMovedPayload>(CUSTOMER_SOCKET_EVENTS.sessionMoved, (payload) => {
    if (guest.session?.sessionId && payload.sessionId !== guest.session.sessionId) {
      // Phien trong cua minh o ban dich da dong de nhan nhom khach vua chuyen toi.
      guest.clearGuestAuth();
      toast(t("guest.tableTaken", { table: payload.tableName }));
      return;
    }
    followTable(payload.tableId, payload.fromTableId);
    toast.success(t("guest.tableMoved", { table: payload.tableName }));
  });

  const hasGuestAuth = guest.isAuthenticatedFor(session.restaurantId, session.branchId, session.tableId);
  const menu = useMenuCatalog(session.restaurantId, session.branchId, hasGuestAuth);
  const restaurant = useRestaurantBranch(session.restaurantId, session.branchId, hasGuestAuth);
  const cart = useCart({
    tableId: session.tableId,
    actorId: guest.session?.name,
    enabled: hasGuestAuth,
    menuItems: menu.items,
    onTable: followTable,
  });
  const { syncCart } = cart;
  // Dat mon xong: tai lai gio va don
  const handleOrderCreated = useCallback(() => {
    // Server da tru cac mon vua dat khoi gio chung; mon khach khac vua them van giu lai.
    void syncCart();
    navigate({ pathname: URL.Orders, search: getSessionSearch(session, location.search) });
  }, [location.search, navigate, syncCart, session]);
  const orders = useCustomerOrders(session.tableId, hasGuestAuth, {
    onOrderCreated: handleOrderCreated,
  });

  // Cap nhat ban dang ngoi khi link QR doi
  const syncSession = useCallback((nextSession: CustomerSession) => {
    setSession((currentSession) => {
      if (
        currentSession.restaurantId === nextSession.restaurantId &&
        currentSession.branchId === nextSession.branchId &&
        currentSession.roomId === nextSession.roomId &&
        currentSession.tableId === nextSession.tableId &&
        currentSession.table.roomName === nextSession.table.roomName &&
        currentSession.table.tableName === nextSession.table.tableName &&
        currentSession.tableLoading === nextSession.tableLoading
      ) {
        return currentSession;
      }

      return nextSession;
    });
  }, []);

  const value = useMemo<GuestAppValue>(() => ({
    session,
    syncSession,
    menu,
    cart,
    orders,
    guest,
    restaurant,
  }), [session, syncSession, menu, cart, orders, guest, restaurant]);

  return (
    <GuestAppContext.Provider value={value}>
      {children}
    </GuestAppContext.Provider>
  );
}
