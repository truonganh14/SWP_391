import { apiBase, authenticatedRequest } from "@/shared/auth";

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
  createdAt?: string;
  updatedAt?: string;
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
  isVegetarian: boolean;
  customTaxRate: number | null;
}

export class MenuApiError extends Error {
  status: number;
  errorCode?: string;

  constructor(message: string, status: number, errorCode?: string) {
    super(message);
    this.status = status;
    this.errorCode = errorCode;
  }
}

export function validateImageUrls(rawUrls: readonly string[]): { urls: string[]; error?: string } {
  const cleaned: string[] = [];
  const seen = new Set<string>();

  for (const raw of rawUrls) {
    const trimmed = raw.trim();
    if (!trimmed) continue;
    try {
      const parsed = new URL(trimmed);
      if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
        return { urls: [], error: `Link ảnh phải bắt đầu bằng http:// hoặc https:// (${trimmed}).` };
      }
    } catch {
      return { urls: [], error: `Link ảnh không hợp lệ: ${trimmed}` };
    }
    if (!seen.has(trimmed)) {
      seen.add(trimmed);
      cleaned.push(trimmed);
    }
  }

  return { urls: cleaned };
}

export function validateMenuItemInput(input: {
  name: string;
  categoryId: string;
  basePrice: string | number;
  customTaxRate?: string | number | null;
  images: readonly string[];
}): { valid: boolean; errors: Record<string, string>; payload?: Omit<DefaultMenuPayload, "description" | "isVegetarian"> } {
  const errors: Record<string, string> = {};
  const trimmedName = input.name.trim();
  const trimmedCategory = input.categoryId.trim();

  if (!trimmedName) {
    errors.name = "Tên món ăn không được để trống.";
  }
  if (!trimmedCategory) {
    errors.categoryId = "Vui lòng chọn danh mục.";
  }

  const priceNum = typeof input.basePrice === "number" ? input.basePrice : Number(String(input.basePrice).trim());
  if (!Number.isFinite(priceNum) || priceNum <= 0) {
    errors.basePrice = "Giá món ăn phải là số lớn hơn 0.";
  }

  let taxValue: number | null = null;
  if (input.customTaxRate !== undefined && input.customTaxRate !== null && String(input.customTaxRate).trim() !== "") {
    const taxNum = typeof input.customTaxRate === "number"
      ? input.customTaxRate
      : Number(String(input.customTaxRate).trim());
    if (!Number.isFinite(taxNum) || taxNum < 0 || taxNum > 100) {
      errors.customTaxRate = "Thuế tùy chỉnh phải từ 0% đến 100%.";
    } else {
      taxValue = taxNum;
    }
  }

  const imageCheck = validateImageUrls(input.images);
  if (imageCheck.error) {
    errors.images = imageCheck.error;
  }

  if (Object.keys(errors).length > 0) {
    return { valid: false, errors };
  }

  return {
    valid: true,
    errors: {},
    payload: {
      name: trimmedName,
      categoryId: trimmedCategory,
      basePrice: priceNum,
      customTaxRate: taxValue,
      images: imageCheck.urls,
    },
  };
}

export function buildDefaultMenuQuery(filter: DefaultMenuFilter): string {
  const params = new URLSearchParams();
  if (filter.search?.trim()) params.set("search", filter.search.trim());
  if (filter.categoryId?.trim()) params.set("categoryId", filter.categoryId.trim());
  if (filter.isActive === "true" || filter.isActive === "false") params.set("isActive", filter.isActive);
  if (filter.isVegetarian === "true" || filter.isVegetarian === "false") params.set("isVegetarian", filter.isVegetarian);
  if (filter.page && filter.page > 0) params.set("page", String(filter.page));
  if (filter.limit && filter.limit > 0) params.set("limit", String(filter.limit));
  const qs = params.toString();
  return qs ? `?${qs}` : "";
}

export function buildBranchMenuQuery(filter: BranchMenuFilter): string {
  const params = new URLSearchParams();
  if (filter.search?.trim()) params.set("search", filter.search.trim());
  if (filter.categoryId?.trim()) params.set("categoryId", filter.categoryId.trim());
  if (filter.isVegetarian === "true" || filter.isVegetarian === "false") params.set("isVegetarian", filter.isVegetarian);
  const qs = params.toString();
  return qs ? `?${qs}` : "";
}

export function formatVnd(amount: number | null | undefined): string {
  if (typeof amount !== "number" || !Number.isFinite(amount)) return "—";
  return `${Math.round(amount).toLocaleString("vi-VN")}đ`;
}

async function requestJson<T>(
  path: string,
  token: string,
  options: { method?: string; body?: unknown; signal?: AbortSignal } = {},
): Promise<{ data: T; pagination?: MenuPagination; message?: string }> {
  const timeout = AbortSignal.timeout(15_000);
  const signal = options.signal ? AbortSignal.any([options.signal, timeout]) : timeout;
  const response = await authenticatedRequest(path, token, {
    method: options.method ?? (options.body === undefined ? "GET" : "POST"),
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
    signal,
  });

  let parsed: Record<string, unknown> | null = null;
  try {
    parsed = (await response.json()) as Record<string, unknown>;
  } catch {
    signal.throwIfAborted();
    parsed = null;
  }

  if (!response.ok) {
    const serverMessage = typeof parsed?.message === "string" && parsed.message
      ? parsed.message
      : "Máy chủ chưa xử lý được yêu cầu menu.";
    const errorCode = typeof parsed?.errorCode === "string" ? parsed.errorCode : undefined;
    throw new MenuApiError(serverMessage, response.status, errorCode);
  }

  return {
    data: parsed?.data as T,
    pagination: parsed?.pagination as MenuPagination | undefined,
    message: typeof parsed?.message === "string" ? parsed.message : undefined,
  };
}

export const menuSocketUrl = apiBase;

export const menuService = {
  async listCategories(token: string, signal?: AbortSignal): Promise<MenuCategory[]> {
    const res = await requestJson<MenuCategory[]>("/api/categories", token, { signal });
    return res.data ?? [];
  },

  async createCategory(token: string, payload: { name: string; isActive?: boolean }): Promise<MenuCategory> {
    const res = await requestJson<MenuCategory>("/api/categories", token, { method: "POST", body: payload });
    return res.data;
  },

  async updateCategory(token: string, id: string, payload: { name?: string; isActive?: boolean }): Promise<MenuCategory> {
    const res = await requestJson<MenuCategory>(`/api/categories/${encodeURIComponent(id)}`, token, {
      method: "PUT",
      body: payload,
    });
    return res.data;
  },

  async setCategoryActive(token: string, id: string, active: boolean): Promise<MenuCategory> {
    const action = active ? "activate" : "deactivate";
    const res = await requestJson<MenuCategory>(`/api/categories/${encodeURIComponent(id)}/${action}`, token, {
      method: "PUT",
    });
    return res.data;
  },

  async deleteCategory(token: string, id: string): Promise<void> {
    await requestJson<unknown>(`/api/categories/${encodeURIComponent(id)}`, token, { method: "DELETE" });
  },

  async listDefaultMenuItems(
    token: string,
    filter: DefaultMenuFilter = {},
    signal?: AbortSignal,
  ): Promise<{ items: DefaultMenuItem[]; pagination: MenuPagination }> {
    const query = buildDefaultMenuQuery(filter);
    const res = await requestJson<DefaultMenuItem[]>(`/api/default-menu-items${query}`, token, { signal });
    return {
      items: res.data ?? [],
      pagination: res.pagination ?? { page: 1, limit: filter.limit ?? 20, total: (res.data ?? []).length, totalPages: 1 },
    };
  },

  async createDefaultMenuItem(token: string, payload: DefaultMenuPayload): Promise<DefaultMenuItem> {
    const res = await requestJson<DefaultMenuItem>("/api/default-menu-items", token, {
      method: "POST",
      body: payload,
    });
    return res.data;
  },

  async updateDefaultMenuItem(
    token: string,
    id: string,
    payload: Partial<DefaultMenuPayload> & { clearCustomTaxRate?: boolean },
  ): Promise<DefaultMenuItem> {
    const res = await requestJson<DefaultMenuItem>(`/api/default-menu-items/${encodeURIComponent(id)}`, token, {
      method: "PUT",
      body: payload,
    });
    return res.data;
  },

  async setDefaultMenuItemActive(token: string, id: string, active: boolean): Promise<void> {
    const action = active ? "activate" : "deactivate";
    await requestJson<unknown>(`/api/default-menu-items/${encodeURIComponent(id)}/${action}`, token, {
      method: "PUT",
    });
  },

  async deleteDefaultMenuItem(token: string, id: string): Promise<void> {
    await requestJson<unknown>(`/api/default-menu-items/${encodeURIComponent(id)}`, token, { method: "DELETE" });
  },

  async deleteDefaultMenuItems(token: string, menuItemIds: string[]): Promise<void> {
    await requestJson<unknown>("/api/default-menu-items", token, {
      method: "DELETE",
      body: { menuItemIds },
    });
  },

  async listBranchMenu(
    token: string,
    branchId: string,
    filter: BranchMenuFilter = {},
    signal?: AbortSignal,
  ): Promise<BranchMenuItemView[]> {
    const query = buildBranchMenuQuery(filter);
    const res = await requestJson<BranchMenuItemView[]>(
      `/api/branches/${encodeURIComponent(branchId)}/menu${query}`,
      token,
      { signal },
    );
    return res.data ?? [];
  },

  async listUnassignedBranchMenu(token: string, branchId: string): Promise<DefaultMenuItem[]> {
    const res = await requestJson<DefaultMenuItem[]>(
      `/api/branches/${encodeURIComponent(branchId)}/menu/unassigned`,
      token,
    );
    return res.data ?? [];
  },

  async assignBranchMenuItem(
    token: string,
    branchId: string,
    menuItemId: string,
    customPrice: number,
  ): Promise<void> {
    await requestJson<unknown>(
      `/api/branches/${encodeURIComponent(branchId)}/menu/${encodeURIComponent(menuItemId)}`,
      token,
      { method: "POST", body: { customPrice } },
    );
  },

  async updateBranchPrice(token: string, branchId: string, menuItemId: string, customPrice: number): Promise<void> {
    await requestJson<unknown>(
      `/api/branches/${encodeURIComponent(branchId)}/menu/${encodeURIComponent(menuItemId)}/price`,
      token,
      { method: "PUT", body: { customPrice } },
    );
  },

  async resetBranchPrice(token: string, branchId: string, menuItemId: string): Promise<void> {
    await requestJson<unknown>(
      `/api/branches/${encodeURIComponent(branchId)}/menu/${encodeURIComponent(menuItemId)}/price`,
      token,
      { method: "DELETE" },
    );
  },

  async updateBranchHidden(token: string, branchId: string, menuItemId: string, hidden: boolean): Promise<void> {
    await requestJson<unknown>(
      `/api/branches/${encodeURIComponent(branchId)}/menu/${encodeURIComponent(menuItemId)}/hidden`,
      token,
      { method: "PUT", body: { hidden } },
    );
  },

  async updateBranchSoldOut(token: string, branchId: string, menuItemId: string, isSoldOut: boolean): Promise<void> {
    await requestJson<unknown>(
      `/api/branches/${encodeURIComponent(branchId)}/menu/${encodeURIComponent(menuItemId)}/sold-out`,
      token,
      { method: "PUT", body: { isSoldOut } },
    );
  },
};
