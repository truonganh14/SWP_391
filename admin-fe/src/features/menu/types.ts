export interface MenuCategory {
  _id: string;
  id?: string;
  restaurantId: string;
  name: string;
  isActive: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface DefaultMenuItem {
  _id: string;
  id?: string;
  restaurantId: string;
  categoryId: string;
  category?: { _id: string; id?: string; name: string } | null;
  name: string;
  description?: string | null;
  images?: string[];
  basePrice: number;
  isActive: boolean;
  isVegetarian: boolean;
  customTaxRate?: number | null;
  createdAt?: string;
  updatedAt?: string;
}

export interface BranchMenuItemView {
  _id: string;
  restaurantId: string;
  name: string;
  description?: string | null;
  images?: string[];
  isVegetarian: boolean;
  basePrice: number;
  price: number;
  taxRate: number;
  category?: { _id: string; name: string } | null;
  branchMenuItemId?: string | null;
  hidden: boolean;
  isSoldOut: boolean;
  dailyQuota?: number | null;
  weeklyQuota?: number | null;
  monthlyQuota?: number | null;
  soldToday?: number;
  soldThisWeek?: number;
  soldThisMonth?: number;
  remainingServings?: number | null;
  quotaExhausted?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface BranchMenuQuotaPayload {
  dailyQuota: number | null;
  weeklyQuota: number | null;
  monthlyQuota: number | null;
}

export interface DefaultMenuFilter {
  search?: string;
  categoryId?: string;
  isActive?: "" | "true" | "false";
  isVegetarian?: "" | "true" | "false";
  page?: number;
  limit?: number;
}

export interface BranchMenuFilter {
  search?: string;
  categoryId?: string;
  isVegetarian?: "" | "true" | "false";
}

export interface MenuPagination {
  page: number;
  limit: number;
  total: number;
  totalPages: number;
}

export interface DefaultMenuPayload {
  name: string;
  categoryId: string;
  description?: string;
  images: string[];
  basePrice: number;
  tags?: string[];
  ingredients?: string[];
  isVegetarian: boolean;
  customTaxRate: number | null;
}

export interface PendingMenuImage {
  id: string;
  file: File;
  previewUrl: string;
}

export interface TopMenuItem {
  itemId: string;
  menuItemId: string;
  name: string;
  quantity: number;
  totalQuantity: number;
  revenue: number;
  totalRevenue: number;
}

export interface TopMenuItemsReport {
  scope: "branch" | "restaurant";
  branchId: string | null;
  timezone: string;
  from: string;
  to: string;
  items: TopMenuItem[];
}

export interface TopMenuItemsQuery {
  branchId?: string;
  from?: string;
  to?: string;
  period?: string;
  limit?: number;
}
