// Cac man cua khach. Khach khong dang nhap tai khoan: quet QR ban -> nhap ten -> nhan guest token.
import { Route, Routes } from "react-router-dom";

import URL from "@/constants/url";
import CartPage from "@/features/cart";
import HomePage from "@/features/home";
import { HomeFeatureProvider } from "@/features/home/context/HomeFeatureContext";
import MenuDetailPage from "@/features/menu-detail";
import OrdersPage from "@/features/orders";

const routes = [
  { path: URL.Home, element: <HomePage /> },
  { path: URL.CustomerMenu, element: <HomePage /> },
  { path: URL.Orders, element: <OrdersPage /> },
  { path: URL.Cart, element: <CartPage /> },
  { path: URL.MenuDetail, element: <MenuDetailPage /> },
  { path: URL.CustomerMenuDetail, element: <MenuDetailPage /> },
];

export default function Router() {
  return (
    <HomeFeatureProvider>
      <Routes>
        {routes.map(({ path, element }) => <Route key={path} path={path} element={element} />)}
      </Routes>
    </HomeFeatureProvider>
  );
}
