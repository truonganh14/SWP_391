import {
  Building2, ChartNoAxesCombined, ChefHat, CreditCard, Database, KeyRound,
  LayoutDashboard, ScrollText, Settings, SquareMenu, Utensils,
} from "lucide-react";

export const navigationGroups = [
  {
    label: "Tổng quan",
    items: [{ path: "/dashboard", label: "Dashboard", icon: LayoutDashboard }],
  },
  {
    label: "Vận hành",
    items: [
      { path: "/branches", label: "Chi Nhánh", icon: Building2 },
      { path: "/dashboard/tables", label: "Bàn & Đơn Hàng", icon: Utensils },
      { path: "/kds", label: "Màn Hình Bếp", icon: ChefHat },
      { path: "/menu", label: "Thực Đơn Gốc", icon: SquareMenu },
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
      { path: "/seed", label: "Seed Dữ Liệu", icon: Database },
    ],
  },
];

export const pages = navigationGroups.flatMap(({ items }) => items);
