// Cac man cua khach. Khach khong dang nhap tai khoan: quet QR ban -> nhap ten -> nhan guest token.
import { Route, Routes } from "react-router-dom";

import { URL } from "@/shared/constants";
import CartPage from "@/features/cart/CartPage";
import MenuPage from "@/features/menu/MenuPage";
import { GuestAppProvider } from "@/shared/GuestAppProvider";
import MenuDetailPage from "@/features/menu/MenuDetailPage";
import OrdersPage from "@/features/orders/OrdersPage";

const routes = [
  { path: URL.Home, element: <MenuPage /> },
  { path: URL.CustomerMenu, element: <MenuPage /> },
  { path: URL.Orders, element: <OrdersPage /> },
  { path: URL.Cart, element: <CartPage /> },
  { path: URL.MenuDetail, element: <MenuDetailPage /> },
  { path: URL.CustomerMenuDetail, element: <MenuDetailPage /> },
];

// Cac trang app khach: thuc don, chi tiet mon, gio hang, don hang
export default function App() {
  return (
    <GuestAppProvider>
      <Routes>
        {routes.map(({ path, element }) => <Route key={path} path={path} element={element} />)}
      </Routes>
    </GuestAppProvider>
  );
}
