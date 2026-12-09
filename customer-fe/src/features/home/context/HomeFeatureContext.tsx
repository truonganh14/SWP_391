import { useCallback, useMemo, useState, type ReactNode } from "react";
import { useLocation, useNavigate } from "react-router-dom";

import URL from "@/constants/url";
import { DEFAULT_BRANCH_ID, DEFAULT_RESTAURANT_ID, DEFAULT_ROOM_ID, DEFAULT_TABLE_ID } from "../constants/menu.constants";
import { useCart } from "../hooks/useCart";
import { useCustomerGuestAuth } from "../hooks/useCustomerGuestAuth";
import { useCustomerOrders } from "../hooks/useCustomerOrders";
import { useMenuCatalog } from "../hooks/useMenuCatalog";
import { useRestaurantBranch } from "../hooks/useRestaurantBranch";
import { getCustomerActorId } from "../services/customer-socket.service";
import {
  HomeFeatureContext,
  type CustomerSession,
  type HomeFeatureContextValue,
} from "./home-feature.context";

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

export function HomeFeatureProvider({ children }: { children: ReactNode }) {
  const navigate = useNavigate();
  const location = useLocation();
  const [session, setSession] = useState<CustomerSession>(defaultSession);
  const guest = useCustomerGuestAuth();
  const hasGuestAuth = guest.isAuthenticatedFor(session.restaurantId, session.branchId, session.tableId);
  const menu = useMenuCatalog(session.restaurantId, session.branchId, hasGuestAuth);
  const restaurant = useRestaurantBranch(session.restaurantId, session.branchId, hasGuestAuth);
  const cart = useCart({
    tableId: session.tableId,
    actorId: getCustomerActorId(guest.session),
    enabled: hasGuestAuth,
    menuItems: menu.items,
  });
  const { syncCart } = cart;
  const handleOrderCreated = useCallback(() => {
    // Server da tru cac mon vua dat khoi gio chung; mon khach khac vua them van giu lai.
    void syncCart();
    // Giu du restaurantId/branchId tren URL (giong useHomeNavigation), neu khong trang Don hang mat ban.
    const search = new URLSearchParams(location.search);
    search.set("restaurantId", session.restaurantId);
    search.set("branchId", session.branchId);
    search.set("roomId", session.roomId);
    search.set("tableId", session.tableId);
    navigate({ pathname: URL.Orders, search: "?" + search.toString() });
  }, [location.search, navigate, syncCart, session.restaurantId, session.branchId, session.roomId, session.tableId]);
  const orders = useCustomerOrders(session.tableId, hasGuestAuth, {
    onOrderCreated: handleOrderCreated,
  });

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

  const value = useMemo<HomeFeatureContextValue>(() => ({
    session,
    syncSession,
    menu,
    cart,
    orders,
    guest,
    restaurant,
  }), [session, syncSession, menu, cart, orders, guest, restaurant]);

  return (
    <HomeFeatureContext.Provider value={value}>
      {children}
    </HomeFeatureContext.Provider>
  );
}
