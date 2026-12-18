import { useLocation, useNavigate } from "react-router-dom";

import CartView from "@/features/home/components/CartView";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import { useHomeNavigation } from "@/features/home/hooks/useHomeNavigation";
import HomeShell from "@/features/home/layouts/HomeShell";
import URL from "@/constants/url";
import { TABS } from "@/constants/tab";
import { useCustomerSession } from "@/features/home/hooks/useCustomerSession";
import { useSyncHomeSession } from "@/features/home/hooks/useSyncHomeSession";
import { usePlaceOrder } from "../home/hooks/usePlaceOrder";

export default function CartPage() {
  const routeSession = useCustomerSession();
  useSyncHomeSession(routeSession);
  const navigate = useNavigate();
  const location = useLocation();
  const navigateTab = useHomeNavigation();
  const { session, cart, orders, guest, menu } = useHomeFeature();
  const { placingOrder, placeOrder } = usePlaceOrder({
    restaurantId: session.restaurantId,
    branchId: session.branchId,
    tableId: session.tableId,
    createdBy: guest.session?.name || "Guest",
    cart: cart.cart,
    onOrderPlaced: async () => {
      menu.refresh();
      await cart.syncCart();
      await orders.loadOrders();
      navigate({ pathname: URL.Orders, search: location.search });
    },
  });

  return (
    <HomeShell
      activeTab={TABS.CART}
      cartCount={cart.totalCount}
      cartTotal={cart.totalPrice}
      customerSession={routeSession}
    >
      <CartView
        table={session.table}
        cart={cart.cart}
        totalPrice={cart.totalPrice}
        placingOrder={placingOrder}
        onChangeTab={navigateTab}
        onUpdateQuantity={cart.updateQuantity}
        onPlaceOrder={placeOrder}
        onCancelOrder={cart.clearCart}
      />
    </HomeShell>
  );
}
