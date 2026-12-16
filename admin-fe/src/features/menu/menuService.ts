import { apiBase, authenticatedRequest } from "@/shared/auth";
import {
  buildBranchMenuQuery,
  buildDefaultMenuQuery,
  buildTopItemsQuery,
  formatVnd,
  validateImageUrls,
  validateMenuItemInput,
} from "./menuValidation";
import type {
  BranchMenuFilter,
  BranchMenuItemView,
  BranchMenuQuotaPayload,
  DefaultMenuFilter,
  DefaultMenuItem,
  DefaultMenuPayload,
  MenuCategory,
  MenuPagination,
  TopMenuItem,
  TopMenuItemsQuery,
  TopMenuItemsReport,
} from "./types";

export {
  buildBranchMenuQuery,
  buildDefaultMenuQuery,
  buildTopItemsQuery,
  formatVnd,
  validateImageUrls,
  validateMenuItemInput,
};
export type {
  BranchMenuFilter,
  BranchMenuItemView,
  BranchMenuQuotaPayload,
  DefaultMenuFilter,
  DefaultMenuItem,
  DefaultMenuPayload,
  MenuCategory,
  MenuPagination,
  TopMenuItem,
  TopMenuItemsQuery,
  TopMenuItemsReport,
};

export class MenuApiError extends Error {
  status: number;
  errorCode?: string;

  constructor(message: string, status: number, errorCode?: string) {
    super(message);
    this.status = status;
    this.errorCode = errorCode;
  }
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

  async updateBranchQuota(
    token: string,
    branchId: string,
    menuItemId: string,
    payload: BranchMenuQuotaPayload,
  ): Promise<void> {
    await requestJson<unknown>(
      `/api/branches/${encodeURIComponent(branchId)}/menu/${encodeURIComponent(menuItemId)}/quota`,
      token,
      { method: "PUT", body: payload },
    );
  },

  async getTopSellingItems(
    token: string,
    query: TopMenuItemsQuery = {},
    signal?: AbortSignal,
  ): Promise<TopMenuItemsReport> {
    const branchId = query.branchId?.trim();
    const path = branchId
      ? `/api/branches/${encodeURIComponent(branchId)}/menu/top-items${buildTopItemsQuery(query, false)}`
      : `/api/menu/top-items${buildTopItemsQuery(query, true)}`;
    const res = await requestJson<TopMenuItemsReport>(path, token, { signal });
    return res.data;
  },
};
