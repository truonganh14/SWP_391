/** Phan quyen menu/trang cua admin-fe theo vai tro. Backend van kiem tra quyen o moi API. */
export type AppRole = "OWNER" | "MANAGER" | "STAFF" | "KDS" | "ADMIN";

const EVERYONE: readonly AppRole[] = ["OWNER", "MANAGER", "STAFF", "KDS", "ADMIN"];

const pageRoles: Record<string, readonly AppRole[]> = {
  "/dashboard": ["OWNER"],
  "/branches": ["OWNER", "MANAGER"],
  "/dashboard/tables": ["OWNER", "MANAGER", "STAFF", "KDS"],
  "/orders": ["OWNER", "MANAGER", "STAFF"],
  "/payments": ["OWNER", "MANAGER", "STAFF"],
  "/kds": ["OWNER", "MANAGER", "KDS"],
  "/order-history": ["OWNER", "MANAGER", "STAFF"],
  "/menu": ["OWNER"],
  "/inventory": ["OWNER", "MANAGER", "STAFF", "KDS"],
  "/payment-settings": ["OWNER"],
  "/reports": ["OWNER"],
  "/subscriptions": ["OWNER"],
  "/settings": ["OWNER"],
  "/change-password": EVERYONE,
  "/seed": ["OWNER"],
};

/** Vai tro co duoc thay/vao trang nay khong. Trang khong co trong bang: chi OWNER. */
export function canAccessPage(path: string, role?: string): boolean {
  if (!role) return true;
  return (pageRoles[path] ?? ["OWNER"]).includes(role as AppRole);
}

/** Trang mac dinh khi vao /dashboard (trang chu) theo vai tro. */
export function homePathFor(role?: string): string {
  switch (role) {
    case "ADMIN": return "/admin/dashboard";
    case "MANAGER": return "/branches";
    case "STAFF": return "/orders";
    case "KDS": return "/kds";
    default: return "/dashboard";
  }
}
