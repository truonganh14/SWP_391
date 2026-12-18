import {
  Building2, ChartNoAxesCombined, ChefHat, ClipboardList, CreditCard, FileSpreadsheet, History, KeyRound, Landmark,
  LayoutDashboard, ScrollText, Settings, SquareMenu, Store, UsersRound, Utensils, Warehouse,
} from "lucide-react";
import { canAccessPage } from "./roleAccess";

export const navigationGroups = [
  {
    label: "Tổng quan",
    items: [{ path: "/dashboard", label: "Dashboard", icon: LayoutDashboard }],
  },
  {
    label: "Vận hành",
    items: [
      { path: "/branches", label: "Chi Nhánh", icon: Building2 },
      { path: "/dashboard/tables", label: "Sơ Đồ Bàn", icon: Utensils },
      { path: "/orders", label: "Đơn Theo Bàn", icon: ClipboardList },
      { path: "/payments", label: "Thanh Toán", icon: CreditCard },
      { path: "/kds", label: "Màn Hình Bếp", icon: ChefHat },
      { path: "/order-history", label: "Lịch Sử Đơn", icon: History },
      { path: "/menu", label: "Thực Đơn Gốc", icon: SquareMenu },
      { path: "/inventory", label: "Kho nguyên liệu", icon: Warehouse },
    ],
  },
  {
    label: "Tài chính & Gói dịch vụ",
    items: [
      { path: "/payment-settings", label: "Cấu Hình Thanh Toán", icon: CreditCard },
      { path: "/reports", label: "Báo Cáo & Thống Kê", icon: ChartNoAxesCombined },
      { path: "/subscriptions", label: "Gói Dịch Vụ", icon: ScrollText },
    ],
  },
  {
    label: "Hệ thống",
    items: [
      { path: "/settings", label: "Cài Đặt Hệ Thống", icon: Settings },
      { path: "/change-password", label: "Đổi Mật Khẩu", icon: KeyRound },
      { path: "/seed", label: "Nhập Dữ Liệu Đầu Vào Cho Quán", icon: FileSpreadsheet },
    ],
  },
];

/** WF1 - Menu rieng cua ADMIN (quan tri he thong), khong lan voi menu cua nha hang. */
export const adminNavigationGroups = [
  {
    label: "Quản trị hệ thống",
    items: [
      { path: "/admin/dashboard", label: "Tổng quan hệ thống", icon: LayoutDashboard },
      { path: "/admin/restaurants", label: "Nhà Hàng", icon: Store },
      { path: "/admin/users", label: "Tài Khoản", icon: UsersRound },
      { path: "/admin/plans", label: "Gói Dịch Vụ", icon: ScrollText },
      { path: "/admin/transactions", label: "Giao Dịch", icon: CreditCard },
      { path: "/admin/billing", label: "Cấu Hình Thanh Toán", icon: Landmark },
    ],
  },
  {
    label: "Tài khoản",
    items: [{ path: "/change-password", label: "Đổi Mật Khẩu", icon: KeyRound }],
  },
];

/** Menu theo vai tro: ADMIN co menu rieng; vai tro trong nha hang chi thay muc minh duoc dung. */
export function navigationFor(role?: string) {
  if (role === "ADMIN") return adminNavigationGroups;
  return navigationGroups
    .map((group) => ({ ...group, items: group.items.filter(({ path }) =>
      canAccessPage(path, role) && !(role === "OWNER" && path === "/payments")) }))
    .filter((group) => group.items.length > 0);
}

/** Trang chua lam (hien trang "se trien khai"): chi menu nha hang, tru cac trang da co. */
export const pages = navigationGroups.flatMap(({ items }) => items);
/** Dung de lay tieu de trang tren Header. */
export const allPages = [...pages, ...adminNavigationGroups.flatMap(({ items }) => items)];
