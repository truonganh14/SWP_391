import { Route, Routes } from "react-router-dom";
import type { ItemRouteType } from "@/types/routes/router.type";

import URL from "@/constants/url";

import ProtectedRoute from "@/routes/ProtectedRoute";
import DefaultLayout from "@/layouts/DefaultLayout";
import CartPage from "@/features/cart";
import HomePage from "@/features/home";
import { HomeFeatureProvider } from "@/features/home/context/HomeFeatureContext";
import OrdersPage from "@/features/orders";
import SuggestionPage from "@/features/suggestions";
import MenuDetailPage from "@/features/menu-detail";

const publicRoutes: ItemRouteType[] = [
  {
    key: URL.Home,
    element: <HomePage />,
    layout: "default",
  },
  {
    key: URL.CustomerMenu,
    element: <HomePage />,
    layout: "default",
  },
  {
    key: URL.Orders,
    element: <OrdersPage />,
    layout: "default",
  },
  {
    key: URL.Cart,
    element: <CartPage />,
    layout: "default",
  },
  {
    key: URL.AiSuggestion,
    element: <SuggestionPage />,
    layout: "default",
  },
  {
    key: URL.MenuDetail,
    element: <MenuDetailPage />,
    layout: "default",
  },
  {
    key: URL.CustomerMenuDetail,
    element: <MenuDetailPage />,
    layout: "default",
  },
];

const protectedRoutes: ItemRouteType[] = [];

export default function Router() {
  return (
    <HomeFeatureProvider>
      <Routes>
        {publicRoutes.map((item) => (
          <Route
            key={item.key}
            path={item.key}
            element={item.element}
          />
        ))}

        {protectedRoutes.map((item) => {
          const routeElement =
            item.layout === "default" ? (
              <DefaultLayout>
                <ProtectedRoute>{item.element}</ProtectedRoute>
              </DefaultLayout>
            ) : (
              <ProtectedRoute>{item.element}</ProtectedRoute>
            );

          return <Route key={item.key} path={item.key} element={routeElement} />;
        })}
      </Routes>
    </HomeFeatureProvider>
  );
}
