// Trang "Don hang" cua khach: lay du lieu roi truyen xuong OrdersView.
// Sua don (WF4) o useOrderEdit.ts, thanh toan (WF3) o useOrderPayment.ts.
import { useLocation, useNavigate } from "react-router-dom";

import { TABS } from "@/constants/tab";
import URL from "@/constants/url";
import OrdersView from "@/features/home/components/OrdersView";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import { useCustomerSession } from "@/features/home/hooks/useCustomerSession";
import { useOrderEdit } from "@/features/home/hooks/useOrderEdit";
import { useOrderPayment } from "@/features/home/hooks/useOrderPayment";
import { useSyncHomeSession } from "@/features/home/hooks/useSyncHomeSession";
import HomeShell from "@/features/home/layouts/HomeShell";
import { canCheckoutOrders } from "@/features/home/utils/order.utils";

export default function OrdersPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const routeSession = useCustomerSession();
  useSyncHomeSession(routeSession);
  const { session, orders, cart, guest, restaurant, menu } = useHomeFeature();
  const actorName = guest.session?.name || "Guest";

  const edit = useOrderEdit({ loadOrders: orders.loadOrders, refreshMenu: menu.refresh });
  const payment = useOrderPayment({ table: session, orders: orders.orders, restaurant: restaurant.data, actorName });

  const handleGoHomeAfterPayment = async () => {
    await orders.loadOrders();
    guest.clearGuestAuth();
    navigate({ pathname: URL.Home, search: location.search });
  };

  return (
    <HomeShell
      activeTab={TABS.ORDER}
      cartCount={cart.totalCount}
      cartTotal={cart.totalPrice}
      customerSession={routeSession}
      liftStaffButton={canCheckoutOrders(orders.orders)}
    >
      <OrdersView
        table={session.table}
        orders={orders.orders}
        activeOrderGuests={cart.activeOrderGuests}
        ordersLoading={orders.ordersLoading}
        onRefresh={orders.loadOrders}
        updatedBy={actorName}
        edit={edit}
        payment={payment}
        restaurant={restaurant.data}
        onGoHome={handleGoHomeAfterPayment}
      />
    </HomeShell>
  );
}
